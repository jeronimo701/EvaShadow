package ru.nanospora.evashadow2;

final class LastDictationChecks {
 private LastDictationChecks(){}
 static void run(){
  var store=new LastDictation();
  var take=new LastDictation.Accumulator();
  var rules=DictationExpertRules.defaults();
  var dict=DictationDictionary.parse("окдеск = Okdesk");
  take.append(DictationProfanity.apply(dict.apply("Проверил окдеск."),true),rules);
  take.append(DictationProfanity.apply(dict.apply("Да, блядь."),true),rules);
  check(store.peek(10,1000)==null,"Interim is not history");
  check(store.complete(take,20,1010,true),"Finished stream not stored");
  check("Проверил Okdesk. Да, бл#дь.".equals(store.peek(21,1011).text()),"Stream must preserve formatted segments");
  take.reset();
  take.append("Черновик отменённой записи",rules);
  take.reset();
  check(!store.complete(take,22,1012,true),"Cancelled/empty run must not replace history");
  check(store.peek(22,1012).text().startsWith("Проверил"),"Earlier finished record was lost");
  take.append("Целый второй текст?",rules);
  check(!store.complete(take,23,1013,false),"Disabled history wrote new text");
  check(store.complete(take,23,1013,true),"Batched transcript not stored");
  check("Целый второй текст?".equals(store.peek(24,1014).text()),"Multiple recordings were merged");
  var entry=store.peek(24,1014);
  var restart=new LastDictation();
  check(restart.restore(entry,25,1015)&&entry.equals(restart.peek(25,1015)),"Persisted entry cannot restore");
  check(!new LastDictation().restore(entry,5,1015),"Pre-reboot elapsed timestamp accepted");
  check(!new LastDictation().restore(entry,25,1000),"Future wall timestamp accepted");
  check(restart.peek(25,1013+LastDictation.TTL_MS)==null,"Wall TTL did not expire");
  check(store.peek(23+LastDictation.TTL_MS,1015)==null,"Elapsed TTL did not expire");
  take.reset();
  take.append("x".repeat(LastDictation.LIMIT+1),rules);
  check(!store.complete(take,26,1016,true),"Oversized text must not be silently truncated");
 }
 private static void check(boolean pass,String reason){if(!pass)throw new AssertionError(reason);}
 public static void main(String[] args){run();}
}
