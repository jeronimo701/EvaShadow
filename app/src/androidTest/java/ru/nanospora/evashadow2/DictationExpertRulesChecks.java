package ru.nanospora.evashadow2;

final class DictationExpertRulesChecks {
 static void run(){
  var defaults=DictationExpertRules.defaults();
  var exact=new DictationExpertRules(false,false);
  var ending=new DictationExpertRules(true,true);
  eq("Несмотря на то, что сейчас 4:17.",ending.finish("Несмотря на то, что сейчас 4:17",true));
  eq("В 18:45.",ending.finish("В 18:45",true));
  eq("Встреча в 9:45?",ending.finish("Встреча в 9:45?",true));
  eq("Сейчас 23:59:58.",ending.finish("Сейчас 23:59:58",true));
  eq("4:17",ending.finish("4:17",true));
  yes(defaults.finalPeriod());
  eq("Готово.",defaults.finish("Готово",true));
  eq("Окна ввода",new DictationExpertRules(true,false).finish("Окна ввода",true));
  eq("Окна ввода",ending.finish("Окна ввода",false));
  eq("Окна ввода.",ending.finish("Окна ввода",true));
  eq("Бл#дь.",ending.finish("Бл#дь",true));
  eq("Два слова.  ",ending.finish("Два слова  ",true));
  eq("План на 5.",ending.finish("План на 5",true));
  for(String unchanged:new String[]{
      "", "   ", "42", "Иду?", "Ничего!", "Пока.", "Пока…", "Ссылка example.org",
      "смотри https://example.dev", "Пиши me@example.org", "Получается 3.14",
      "Цена 9,90","Релиз v1.2","Тег #техника","Путь C:\\tmp", "Пусто\n","Слово\t","«Да»","Тест -" }){
   eq(unchanged,ending.finish(unchanged,true));
  }
  yes(defaults.spaceBetween("Окна ввода.","Да"));
  yes(!exact.spaceBetween("Окна ввода.","Да"));
  yes(!defaults.spaceBetween("3.","14"));
  yes(!defaults.spaceBetween("Готово."," Да"));
 }
 private static void eq(String want,String got){if(!want.equals(got))throw new AssertionError(got+" != "+want);}
 private static void yes(boolean ok){if(!ok)throw new AssertionError("Unexpected expert seam formatting");}
 public static void main(String[] args){run();}
}
