package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.concurrent.Callable;

final class WeatherForecastChecks {
    public static void main(String[] args){format();System.out.println("WeatherForecastChecks format passed");}

    static void format(){
        var data=fixture();
        String value=data.summary();
        has(value,"Сейчас −4°, солнечно.");
        has(value,"Ощущается как −9°.");
        has(value,"Ветер: 4,6 м/с, с северо-запада.");
        has(value,"Сегодня от −7° до −1°.");
        if(value.contains("\\n")||value.split("\n").length!=4)throw new AssertionError("Not multiline: "+value);
        has(new WeatherData(null,1,0,-1,4,null,.1,20d,false).summary(),"ясно");
        has(new WeatherData(null,1,61,-1,4,null,.1,20d,false).summary(),"почти штиль");
        eq(WeatherData.bearing(359),"с севера");eq(WeatherData.bearing(225),"с юго-запада");
    }

    static void run()throws Exception{
        format();
        periods();
        var parsed=WeatherData.parse(WeatherData.City.MOSCOW,"""
            {"current_units":{"wind_speed_10m":"m/s"},"current":{"temperature_2m":-4,"weather_code":0,
             "apparent_temperature":-9,"wind_speed_10m":4.6,"wind_direction_10m":315,"is_day":1},
             "daily":{"temperature_2m_min":[-7],"temperature_2m_max":[-1]}}
            """);
        eq(parsed.city(),WeatherData.City.MOSCOW);eq(parsed.summary(),fixture().summary());
        var unusual=WeatherData.parse(null,"""
            {"current_units":{"wind_speed_10m":"km/h"},"current":{"temperature_2m":-4,"weather_code":0,
             "apparent_temperature":-900,"wind_speed_10m":4.6,"wind_direction_10m":315},
             "daily":{"temperature_2m_min":[-7],"temperature_2m_max":[-1]}}
            """);
        eq(unusual.apparent(),null);eq(unusual.windSpeed(),null);eq(unusual.daylight(),false);
    }

    static void periods()throws Exception{
        eq(WeatherPlaces.command("Погода на завтра.").period(),WeatherData.Period.TOMORROW);
        eq(WeatherPlaces.command("Погода на неделю").city(),null);
        eq(WeatherPlaces.command("Погода на неделю").period(),WeatherData.Period.WEEK);
        eq(WeatherPlaces.command("Какая погода будет завтра во Владивостоке?").city(),"владивосток");
        eq(WeatherPlaces.command("Погода на неделю в Екатеринбурге").city(),"екатеринбург");
        eq(WeatherPlaces.command("Погода в Москве на завтра").period(),WeatherData.Period.TOMORROW);
        eq(WeatherPlaces.command("Погода в Москве на неделю").city(),"москва");
        eq(WeatherPlaces.command("Погода на завтра в Москве на неделю"),null);
        eq(WeatherPlaces.command("Погода во Владивостоке сейчас").period(),WeatherData.Period.NOW);
        has(WeatherData.query("55.7","37.6","auto",WeatherData.Period.TOMORROW),"forecast_days=2");
        has(WeatherData.query("55.7","37.6","auto",WeatherData.Period.WEEK),"forecast_days=7");
        String two="""
            {"daily":{"time":["2026-12-07","2026-12-08"],
             "temperature_2m_min":[-20,-7],"temperature_2m_max":[-15,-1],"weather_code":[3,71]}}
            """;
        eq(WeatherData.dailySummary(WeatherData.Period.TOMORROW,two),"Завтра, 8 декабря: −7° … −1°, снег.");
        String seven="""
            {"daily":{"time":["2026-12-07","2026-12-08","2026-12-09","2026-12-10","2026-12-11","2026-12-12","2026-12-13"],
             "temperature_2m_min":[-1,-1,-1,-1,-1,-1,-1],"temperature_2m_max":[2,2,2,2,2,2,2],"weather_code":[0,1,2,3,45,61,71]}}
            """;
        String week=WeatherData.dailySummary(WeatherData.Period.WEEK,seven);
        eq(week.split("\\n").length,7);
        has(week,"Сегодня, 7 декабря");
        has(week,"13 декабря: −1° … +2°, снег.");
        try{
            WeatherData.dailySummary(WeatherData.Period.TOMORROW,two.replace("2026-12-08","2026-12-09"));
            throw new AssertionError("Skipped date accepted");
        }catch(java.io.IOException expected){}
    }

    static void ui(Instrumentation in)throws Exception{
        var intent=new Intent(in.getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        var a=(MainActivity)in.startActivitySync(intent);
        var settings=MainActivity.class.getDeclaredMethod("showSettings",boolean.class);settings.setAccessible(true);
        var forecast=MainActivity.class.getDeclaredMethod("weatherForecast",String.class,String.class,WeatherData.Period.class,Callable.class);
        forecast.setAccessible(true);
        var status=MainActivity.class.getDeclaredField("status");status.setAccessible(true);
        var error=new Throwable[1];
        try{
            in.runOnMainSync(()->{
                try{
                    settings.invoke(a,true);
                    var commands=find(a.getWindow().getDecorView(),"Фразы, приложения, погода",true);
                    if(commands==null||!commands.performClick())throw new AssertionError("Commands settings tile missing");
                    var weather=find(a.getWindow().getDecorView(),"Проверить погоду",true);
                    if(weather==null||!weather.performClick())throw new AssertionError("Weather settings entry missing");
                    if(find(a.getWindow().getDecorView(),"Название города",true)==null)
                        throw new AssertionError("No inline city field inside Activity decor");
                    forecast.invoke(a,"Тестовый город",null,WeatherData.Period.NOW,(Callable<String>)()->fixture().summary());
                }catch(Throwable failure){error[0]=failure;}
            });
            if(error[0]!=null)throw new AssertionError(error[0]);
            var result=new boolean[1];
            for(int i=0;i<30;i++){
                in.runOnMainSync(()->result[0]=find(a.getWindow().getDecorView(),"Сейчас −4°, солнечно.",true)!=null);
                if(result[0])break;
                Thread.sleep(65);
            }
            if(!result[0])throw new AssertionError("Forecast did not appear inside Activity decor");
            in.runOnMainSync(()->{
                try{
                    if(((View)status.get(a)).isShown())throw new AssertionError("Duplicate status row still visible");
                    if(find(a.getWindow().getDecorView(),"Источник: Open-Meteo",true)==null)
                        throw new AssertionError("Forecast source missing");
                }catch(Throwable failure){error[0]=failure;}
            });
            if(error[0]!=null)throw new AssertionError(error[0]);
        }finally{in.runOnMainSync(a::finish);}
    }

    private static View find(View v,String text,boolean checkVisibility){
        if(checkVisibility&&!v.isShown())return null;
        if(v instanceof TextView t&&(t.getText().toString().contains(text)
                ||(t.getHint()!=null&&text.contentEquals(t.getHint()))))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){
            View child=find(g.getChildAt(i),text,checkVisibility);if(child!=null)return child;
        }
        return null;
    }
    private static WeatherData fixture(){return new WeatherData(WeatherData.City.MOSCOW,-4,0,-7,-1,-9d,4.6,315d,true);}
    private static void has(String text,String piece){if(!text.contains(piece))throw new AssertionError(piece+" not in "+text);}
    private static void eq(Object actual,Object expected){
        if(!java.util.Objects.equals(actual,expected))throw new AssertionError(actual+" != "+expected);
    }
}