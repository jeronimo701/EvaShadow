package ru.nanospora.evashadow2;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

/** Deliberate, foreground-only search for the typed city via Open-Meteo. */
final class WeatherPlaces {
    private static final String URL_BASE="https://geocoding-api.open-meteo.com/v1/search?name=";
    private static final int LIMIT=65536;
    record Place(String name,String region,double latitude,double longitude){
        String label(){return region.isEmpty()?name:name+", "+region;}
    }

    record Command(String city,WeatherData.Period period) {
        boolean chooseCity(){return city==null;}
    }
    private static final String PERIOD="сейчас|сегодня|на сегодня|завтра|на завтра|на неделю|на семь дней|на 7 дней";
    private static final Pattern WEATHER_COMMAND=Pattern.compile(
        "^(?:(?:покажи|провер(?:ь|ить)|посмотри|скажи|расскажи|узнай|какая) +)?"
        +"(?:погода|погоду|прогноз погоды)(?: будет)?(?: ("+PERIOD+"))?"
        +"(?: (?:в|во) (.+?))?(?: (?:будет )?("+PERIOD+"))?$");
    private static final Pattern CITY_ONLY=Pattern.compile(
        "[\\p{L}\\p{M}]+(?:[- ]+[\\p{L}\\p{M}]+){0,5}(?:, *[\\p{L}\\p{M}]+(?:[- ]+[\\p{L}\\p{M}]+){0,4})?");
    private static final Pattern NOT_CITY=Pattern.compile(
        "(?:^|[ ,])(?:завтра|послезавтра|через|потом|затем|сегодня|сейчас|неделю|дней|включи|открой|позвони|напиши|скажи|адрес|пароль|номер|какая|будет)(?=$|[ ,])");
    private static final Map<String,String> PLACE_FORMS=Map.ofEntries(
        Map.entry("москве","москва"),Map.entry("люберцах","люберцы"),
        Map.entry("владивостоке","владивосток"),Map.entry("екатеринбурге","екатеринбург"),
        Map.entry("петербурге","санкт-петербург"),Map.entry("питере","санкт-петербург"),
        Map.entry("нижнем новгороде","нижний новгород"),Map.entry("великом новгороде","великий новгород"),
        Map.entry("ростове-на-дону","ростов-на-дону"),Map.entry("комсомольске-на-амуре","комсомольск-на-амуре"),
        Map.entry("казани","казань"),Map.entry("твери","тверь"),Map.entry("перми","пермь"),
        Map.entry("рязани","рязань"),Map.entry("астрахани","астрахань"),Map.entry("тюмени","тюмень"),
        Map.entry("самаре","самара"),Map.entry("уфе","уфа"),
        Map.entry("якутске","якутск"),Map.entry("орле","орел"),Map.entry("туле","тула"),
        Map.entry("воронеже","воронеж"),Map.entry("чите","чита"),Map.entry("находке","находка"),
        Map.entry("владимире","владимир"),Map.entry("вологде","вологда"),Map.entry("костроме","кострома"),
        Map.entry("махачкале","махачкала"),Map.entry("пензе","пенза"),Map.entry("ярославле","ярославль"),
        Map.entry("сочи","сочи"),Map.entry("киеве","киев"),Map.entry("минске","минск"),
        Map.entry("париже","париж"),Map.entry("лондоне","лондон"),Map.entry("берлине","берлин")
    );
    private static final Pattern COMMON_CASE_END=Pattern.compile("(?<=[а-я])(?:бурге|ске|городе|граде|порте|роге|гурте|рске|инбурге)$");

    static Command command(String raw){
        var parsed=WEATHER_COMMAND.matcher(Commands.stripCourtesy(raw));
        if(!parsed.matches())return null;
        String leading=parsed.group(1),trailing=parsed.group(3);
        if(leading!=null&&trailing!=null)return null;
        WeatherData.Period period=WeatherData.Period.from(leading!=null?leading:trailing);
        String phrase=parsed.group(2);
        if(phrase==null)return new Command(null,period);
        phrase=query(phrase);
        if(phrase==null||!CITY_ONLY.matcher(phrase).matches()||NOT_CITY.matcher(phrase).find())return null;
        return new Command(nominative(phrase),period);
    }

    static String nominative(String phrase){
        int split=phrase.indexOf(',');
        String city=(split==-1?phrase:phrase.substring(0,split)).strip();
        String key=key(city);
        String named=PLACE_FORMS.get(key);
        if(named==null)named=COMMON_CASE_END.matcher(key).find()?city.substring(0,city.length()-1):city;
        return named+(split==-1?"":", "+phrase.substring(split+1).strip());
    }

    static Place uniqueExact(String query,List<Place> places){
        String requested=key(query.split(",",2)[0]);
        Place exact=null;
        for(var candidate:places){
            if(!requested.equals(key(candidate.name())))continue;
            if(exact!=null)return null;
            exact=candidate;
        }
        return exact;
    }

    private static String key(String raw){
        return raw.strip().toLowerCase(Locale.ROOT).replace('ё','е').replaceAll(" +"," ");
    }

    static String query(String raw) {
        if(raw==null)return null;
        String city=raw.strip().replaceAll("[.!?…]+$","").strip();
        return city.matches("[\\p{L}\\p{M}\\p{N} .\\-’',]{2,80}")
                &&city.codePoints().filter(Character::isLetterOrDigit).count()>=2?city:null;
    }

    static List<Place> search(String raw) throws IOException {
        String name=query(raw);
        if(name==null)throw new IOException("Invalid city");
        String request=URL_BASE+URLEncoder.encode(name,StandardCharsets.UTF_8.name())+"&count=8&language=ru&format=json";
        var c=(HttpsURLConnection)new URL(request).openConnection();
        c.setConnectTimeout(4500);c.setReadTimeout(4500);c.setUseCaches(false);
        c.setInstanceFollowRedirects(false);c.setRequestMethod("GET");
        c.setRequestProperty("Accept","application/json");
        long start=System.nanoTime();
        try{
            if(c.getResponseCode()!=200||c.getContentLengthLong()>LIMIT)throw new IOException("City service unavailable");
            try(InputStream in=c.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream(1024)){
                byte[] buf=new byte[4096]; int n;
                while((n=in.read(buf))!=-1){
                    if(out.size()+n>LIMIT||System.nanoTime()-start>10_000_000_000L)throw new IOException("City response limited");
                    out.write(buf,0,n);
                }
                return parse(new String(out.toByteArray(),StandardCharsets.UTF_8));
            }
        }finally{c.disconnect();}
    }

    static List<Place> parse(String data) throws IOException {
        try{
            JSONTokener tokener=new JSONTokener(data);
            if(!(tokener.nextValue() instanceof JSONObject object)||tokener.nextClean()!=0||object.optBoolean("error"))
                throw new JSONException("Invalid city response");
            if(!object.has("results"))return List.of();
            JSONArray array=object.getJSONArray("results");
            var results=new ArrayList<Place>();
            for(int i=0;i<array.length()&&i<8;i++){
                JSONObject item=array.optJSONObject(i);if(item==null)continue;
                String name=text(item,"name");
                double lat=item.optDouble("latitude"),lon=item.optDouble("longitude");
                if(name.isEmpty()||!Double.isFinite(lat)||!Double.isFinite(lon)||Math.abs(lat)>90||Math.abs(lon)>180)continue;
                var region=new LinkedHashSet<String>();
                for(String key:new String[]{"admin2","admin1","country"}){
                    String part=text(item,key);
                    if(!part.isEmpty()&&!part.equalsIgnoreCase(name))region.add(part);
                }
                Place place=new Place(name,String.join(", ",region),lat,lon);
                if(!results.contains(place))results.add(place);
            }
            return List.copyOf(results);
        }catch(JSONException ex){throw new IOException("Invalid city data",ex);}
    }

    private static String text(JSONObject item,String key){
        Object v=item.opt(key);
        if(!(v instanceof String s))return "";
        s=s.replaceAll("[\\p{Cntrl}\\p{Cf}]+"," ").strip();
        return s.length()<=100?s:"";
    }
}