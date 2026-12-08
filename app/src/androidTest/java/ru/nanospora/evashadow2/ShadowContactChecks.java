package ru.nanospora.evashadow2;

final class ShadowContactChecks {
    public static void main(String[] args){run();System.out.println("ShadowContactChecks passed");}

    static void run(){
        equal(ShadowContacts.parse("Ева, позвони Варваре."),new ShadowContacts.Request(false,"варваре",""));
        equal(ShadowContacts.parse("Позвони Варваре Петровой"),new ShadowContacts.Request(false,"варваре петровой",""));
        equal(ShadowContacts.parse("Напиши SMS Варваре: Буду через десять минут."),
                new ShadowContacts.Request(true,"варваре","Буду через десять минут."));
        equal(ShadowContacts.parse("Напиши смс Варваре с текстом Добрый день!"),
                new ShadowContacts.Request(true,"варваре","Добрый день!"));
        equal(ShadowContacts.parse("Напиши смс Варваре"),new ShadowContacts.Request(true,"варваре",""));
        equal(ShadowContacts.parse("Позвони +7 (999) 123-45-67"),null);
        equal(ShadowContacts.parse("Позвони *100#"),null);
        equal(ShadowContacts.parse("Не звони Варваре"),null);
        equal(ShadowContacts.parse("Позвони Варваре и Пете"),null);
        equal(ShadowContacts.parse("Отправь SMS Варваре: Текст"),null);
        equal(ShadowContacts.matches("варваре","Варвара Петрова"),true);
        equal(ShadowContacts.matches("варваре","Варвара Иванова"),true);
        equal(ShadowContacts.matches("варваре петровой","Петрова Варвара"),true);
        equal(ShadowContacts.matches("варваре петровой","Варвара Иванова"),false);
        equal(ShadowContacts.matches("варваре","Варварушка"),false);
        equal(ShadowContacts.matches("сергею","Сергей Тест"),true);
        equal(ShadowContacts.matches("марии","Мария Тест"),true);
        equal(ShadowContacts.matches("игорю","Игорь Тест"),true);
        equal(ShadowContacts.matches("федору","Фёдор Тест"),true);
        equal(ShadowContacts.dialable("+7 (999) 123-45-67"),"+79991234567");
        equal(ShadowContacts.dialable("+79991234567,123"),null);
        equal(ShadowContacts.dialable("*100#"),null);
    }
    private static void equal(Object actual,Object expected){
        if(!java.util.Objects.equals(actual,expected))throw new AssertionError(actual+" != "+expected);
    }
}