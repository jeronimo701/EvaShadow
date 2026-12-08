package ru.nanospora.evashadow2;
final class DictationSpacingChecks {
 static void run(){
  check("Окна ввода.","Да, поэтому надо",true);
  check("У меня вставилось.","И тут продолжение",true);
  check("отрабатывать","Вот такая",true); // Do not infer missing terminal marks.
  check("Да!","это работает",true);
  check("Он ушёл?»","А потом вернулся",true);
  check("Вот так…","Понятно",true);
  check("cafe\u0301","Encore",true);
  check("𐐨\u0301","𐐀",true);
  check("Слова","?",false);
  check("Готово."," Да",false);
  check("Готово.\u00a0","Да",false);
  check("Число 3.","14",false);
  check("v2.","10",false);
  check("example.","COM",false);
  check("Фото.","JPG",false);
  check("https://example.","Org",false);
  check("https://example.org?","Lang=ru",false);
  check("a@foo.","сайт",false);
  check("А.","Иванов",false);
  check("т. е.","Да",false);
  check("слово—","продолжение",false);
 }
 private static void check(String left,String right,boolean expected){
  boolean found=DictationSpacing.spaceBetween(left,right);
  if(found!=expected)throw new AssertionError(left+" | "+right+" expected space="+expected);
 }
 public static void main(String[] args){run();}
}
