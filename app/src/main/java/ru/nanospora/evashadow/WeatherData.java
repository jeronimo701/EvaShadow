package ru.nanospora.evashadow;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;

/** Forecast request; Open-Meteo receives coordinates and a time-zone mode, not device location. */
public record WeatherData(City city, double temperature, int code, double min, double max,
                          Double apparent, Double windSpeed, Double windDirection, boolean daylight) {
    public static final String SOURCE_LABEL = "Open-Meteo";
    public static final String SOURCE_URL = "https://open-meteo.com/";
    private static final String ENDPOINT = "https://api.open-meteo.com/v1/forecast";
    private static final int RESPONSE_LIMIT = 16384;
    private static final int TIMEOUT_MS = 4500;

    public enum City {
        MOSCOW("Москва", "55.7558", "37.6176"),
        LYUBERTSY("Люберцы", "55.6772", "37.8932");
        private final String label, latitude, longitude;
        City(String label, String latitude, String longitude) {
            this.label=label; this.latitude=latitude; this.longitude=longitude;
        }
        public String label() { return label; }
    }

    /** Blocking: call on a worker, never the main thread. Does not follow redirects. */
    public static WeatherData fetch(City city) throws IOException {
        if(city==null)throw new IOException("No forecast city");
        return fetch(city,city.latitude,city.longitude,"Europe%2FMoscow");
    }

    static WeatherData fetch(WeatherPlaces.Place city) throws IOException {
        return fetch(null,Double.toString(city.latitude()),Double.toString(city.longitude()),"auto");
    }

    private static WeatherData fetch(City city,String latitude,String longitude,String zone) throws IOException {
        String query="?latitude="+latitude+"&longitude="+longitude
                +"&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,wind_direction_10m,is_day"
                +"&daily=temperature_2m_min,temperature_2m_max"
                +"&temperature_unit=celsius&wind_speed_unit=ms&timezone="+zone+"&forecast_days=1";
        HttpsURLConnection connection=(HttpsURLConnection)new URL(ENDPOINT+query).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(TIMEOUT_MS);
        connection.setReadTimeout(TIMEOUT_MS);
        connection.setInstanceFollowRedirects(false);
        connection.setUseCaches(false);
        connection.setRequestProperty("Accept","application/json");
        long started=System.nanoTime();
        try {
            if(connection.getResponseCode()!=200)throw new IOException("Weather service unavailable");
            if(connection.getContentLengthLong()>RESPONSE_LIMIT)throw new IOException("Weather response too large");
            try(InputStream in=connection.getInputStream();
                ByteArrayOutputStream out=new ByteArrayOutputStream(1024)){
                byte[] buffer=new byte[1024];
                int n;
                while((n=in.read(buffer))!=-1) {
                    if(out.size()+n>RESPONSE_LIMIT)throw new IOException("Weather response too large");
                    if(System.nanoTime()-started>10_000_000_000L)throw new IOException("Weather response took too long");
                    out.write(buffer,0,n);
                }
                return parse(city,new String(out.toByteArray(),StandardCharsets.UTF_8));
            }
        } catch(SecurityException e) {
            throw new IOException("Weather network access unavailable",e);
        } finally {
            connection.disconnect();
        }
    }

    static WeatherData parse(City city,String payload) throws IOException {
        try {
            JSONTokener tokener=new JSONTokener(payload);
            Object value=tokener.nextValue();
            if(!(value instanceof JSONObject response)||tokener.nextClean()!=0||response.optBoolean("error"))
                throw new JSONException("Invalid weather response");
            JSONObject current=response.getJSONObject("current");
            JSONObject daily=response.getJSONObject("daily");
            double now=temperature(current.get("temperature_2m"));
            double min=temperature(first(daily,"temperature_2m_min"));
            double max=temperature(first(daily,"temperature_2m_max"));
            int weather=weatherCode(current.get("weather_code"));
            if(min>max)throw new JSONException("Invalid daily range");
            Double apparent=optional(current,"apparent_temperature",-115,85);
            Double wind=optional(current,"wind_speed_10m",0,150);
            Double direction=optional(current,"wind_direction_10m",0,360);
            JSONObject units=response.optJSONObject("current_units");
            if(units!=null&&units.has("wind_speed_10m")&&!"m/s".equals(units.optString("wind_speed_10m")))wind=null;
            return new WeatherData(city,now,weather,min,max,apparent,wind,direction,current.optInt("is_day",0)==1);
        } catch(JSONException e) {
            throw new IOException("Invalid weather data",e);
        }
    }

    private static Object first(JSONObject object,String key) throws JSONException {
        JSONArray array=object.getJSONArray(key);
        if(array.length()!=1)throw new JSONException("Expected one forecast day");
        return array.get(0);
    }
    private static double temperature(Object value) throws JSONException {
        if(!(value instanceof Number n))throw new JSONException("Expected temperature");
        double degrees=n.doubleValue();
        if(!Double.isFinite(degrees)||degrees< -90||degrees>65)throw new JSONException("Temperature out of range");
        return degrees;
    }
    private static int weatherCode(Object value) throws JSONException {
        if(!(value instanceof Number n))throw new JSONException("Expected weather code");
        double code=n.doubleValue();
        if(!Double.isFinite(code)||code<0||code>99||code!=Math.rint(code))
            throw new JSONException("Invalid weather code");
        return (int)code;
    }
    private static Double optional(JSONObject source,String name,double min,double max) {
        if(!(source.opt(name) instanceof Number n))return null;
        double value=n.doubleValue();
        return Double.isFinite(value)&&value>=min&&value<=max?value:null;
    }
    public String summary() {
        String current=code==0&&daylight?"солнечно":condition(code);
        StringBuilder out=new StringBuilder("Сейчас ").append(degrees(temperature)).append(", ").append(current).append('.');
        if(apparent!=null)out.append("\nОщущается как ").append(degrees(apparent)).append('.');
        if(windSpeed!=null){
            out.append("\nВетер: ");
            if(windSpeed<.3)out.append("почти штиль");
            else{
                out.append(String.format(Locale.forLanguageTag("ru-RU"),"%.1f м/с",windSpeed));
                if(windDirection!=null)out.append(", ").append(bearing(windDirection));
            }
            out.append('.');
        }
        return out.append("\nСегодня от ").append(degrees(min)).append(" до ").append(degrees(max)).append('.').toString();
    }
    static String bearing(double direction) {
        String[] origins={"с севера","с северо-востока","с востока","с юго-востока",
            "с юга","с юго-запада","с запада","с северо-запада"};
        return origins[((int)Math.floor((direction+22.5)/45))%origins.length];
    }
    private static String degrees(double value) {
        long degree=Math.round(value);
        return (degree>0?"+":"") + String.format(Locale.ROOT,"%d°",degree).replace('-', '−');
    }
    private static String condition(int code) {
        return switch(code) {
            case 0 -> "ясно";
            case 1 -> "преимущественно ясно";
            case 2 -> "переменная облачность";
            case 3 -> "пасмурно";
            case 45,48 -> "туман";
            case 51,53,55 -> "морось";
            case 56,57 -> "ледяная морось";
            case 61,63,65 -> "дождь";
            case 66,67 -> "ледяной дождь";
            case 71,73,75 -> "снег";
            case 77 -> "снежные зёрна";
            case 80,81,82 -> "ливень";
            case 85,86 -> "снегопад";
            case 95,97 -> "гроза";
            case 96,99 -> "гроза с градом";
            default -> "осадки не определены";
        };
    }
}
