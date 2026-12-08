package ru.nanospora.evashadow2;

final class WeatherPlaceChecks {
    static void run() throws Exception {
        equal(WeatherPlaces.query("  Санкт-Петербург. "), "Санкт-Петербург");
        equal(WeatherPlaces.query("Париж, Франция"), "Париж, Франция");
        equal(WeatherPlaces.query("  \n "),null);
        equal(WeatherPlaces.query("Москва&count=100"),null);
        equal(WeatherPlaces.command("Погода во Владивостоке?").city(),"владивосток");
        equal(WeatherPlaces.command("Ева, скажи погоду в Екатеринбурге сегодня.").city(),"екатеринбург");
        equal(WeatherPlaces.command("Какая погода сегодня в Москве?").city(),"москва");
        equal(WeatherPlaces.command("Покажи погоду в Люберцах").city(),"люберцы");
        equal(WeatherPlaces.command("Погода сегодня").chooseCity(),true);
        equal(WeatherPlaces.command("Погода в Санкт-Петербурге").city(),"санкт-петербург");
        equal(WeatherPlaces.command("Погода в Нижнем Новгороде").city(),"нижний новгород");
        equal(WeatherPlaces.command("Погода в Томске").city(),"томск");
        equal(WeatherPlaces.command("Погода в Сочи").city(),"сочи");
        equal(WeatherPlaces.command("Погода в Екатеринбурге и потом открой настройки"),null);
        equal(WeatherPlaces.command("Погода в Екатеринбурге завтра").period(),WeatherData.Period.TOMORROW);
        equal(WeatherPlaces.parse("{}").size(),0);
        String payload = """
          {"results":[
            {"name":"Париж","latitude":48.85341,"longitude":2.3488,"admin1":"Иль-де-Франс","country":"Франция"},
            {"name":"Париж","latitude":33.66094,"longitude":-95.55551,"admin1":"Техас","country":"США"},
            {"name":"Некорректные координаты","latitude":94,"longitude":0}
          ]}
          """;
        var places=WeatherPlaces.parse(payload);
        equal(places.size(),2);
        equal(WeatherPlaces.uniqueExact("париж",places),null);
        equal(WeatherPlaces.uniqueExact("париж, франция",java.util.List.of(places.get(0))),places.get(0));
        equal(places.get(0).label(),"Париж, Иль-де-Франс, Франция");
        equal(places.get(1).label(),"Париж, Техас, США");
    }
    private static void equal(Object a,Object b) {
        if(!java.util.Objects.equals(a,b))throw new AssertionError(a+" != "+b);
    }
}