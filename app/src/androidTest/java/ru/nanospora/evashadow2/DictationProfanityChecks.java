package ru.nanospora.evashadow2;

final class DictationProfanityChecks {
 static void run(){
  eq("бл#дь, БЛ#ДЬ, Бл#дЬ!",DictationProfanity.apply("блядь, БЛЯДЬ, БлядЬ!",true));
  eq("х#й, нах#й, ох#еть, х#йня.",DictationProfanity.apply("хуй, нахуй, охуеть, хуйня.",true));
  eq("п#здец, сп#здили, за#бали, долбо#б",
      DictationProfanity.apply("пиздец, спиздили, заебали, долбоёб",true));
  eq("М#дак, #б, #баный",DictationProfanity.apply("Мудак, Ёб, ёбаный",true));
  eq("блядь",DictationProfanity.apply("блядь",false));
  eq("с#ка, С#КА, с#кой; п#дор, п#дора, П#ДОРЫ",DictationProfanity.apply("сука, СУКА, сукой; пидор, пидора, ПИДОРЫ",true));
  eq("сук, сучок, сукно, суккулент, педаль, пиджак, гусука, пидор2",DictationProfanity.apply("сук, сучок, сукно, суккулент, педаль, пиджак, гусука, пидор2",true));
  eq("сука, пидор",DictationProfanity.apply("сука, пидор",false));
  String clean="пилотка, страхуй, рубля, учёба, учеба, сучок, потреблять, колебаться, вебинар, себе, хулиган, художник, худая, мандат, мудрость, хуй_путь, аблядь, блядь2";
  eq(clean,DictationProfanity.apply(clean,true));
  eq("«бл#дь»\nх#й-п#здец",DictationProfanity.apply("«блядь»\nхуй-пиздец",true));
  String filtered=DictationProfanity.apply("блядь # хуй",true);
  eq(filtered,DictationProfanity.apply(filtered,true));
 }
 private static void eq(String want,String got){if(!want.equals(got))throw new AssertionError(got+" != "+want);}
 public static void main(String[] args){run();}
}
