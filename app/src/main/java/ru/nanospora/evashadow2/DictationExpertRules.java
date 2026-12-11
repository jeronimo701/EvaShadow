package ru.nanospora.evashadow2;

import java.util.regex.Pattern;

/** Deterministic formatting of recognized dictation, never of microphone input or commands. */
record DictationExpertRules(boolean smartSpacing,boolean finalPeriod) {
 static DictationExpertRules defaults(){return new DictationExpertRules(true,true);}
 private static final Pattern COMPACT=Pattern.compile(
     "[\\p{L}\\p{N}][.,:][\\p{L}\\p{N}]");
 private static final Pattern CLOCK=Pattern.compile("(?:[01]?[0-9]|2[0-3]):[0-5][0-9](?::[0-5][0-9])?");
 boolean spaceBetween(String before,String after){
  return smartSpacing&&DictationSpacing.spaceBetween(before,after);
 }
 String finish(String text,boolean wholeResult){
  if(!finalPeriod||!wholeResult||text.isEmpty())return text;
  int end=text.length();
  while(end>0){
   int cp=text.codePointBefore(end);
   if(cp=='\n'||cp=='\r'||cp=='\t')return text; // Keep explicit dictionary control sequences.
   if(!Character.isWhitespace(cp)&&!Character.isSpaceChar(cp))break;
   end-=Character.charCount(cp);
  }
  if(end==0||!text.codePoints().anyMatch(Character::isLetter))return text;
  int tail=text.codePointBefore(end),kind=Character.getType(tail);
  if(!Character.isLetterOrDigit(tail)&&kind!=Character.NON_SPACING_MARK&&kind!=Character.COMBINING_SPACING_MARK)return text;
  int start=end;
  while(start>0){
   int cp=text.codePointBefore(start);
   if(Character.isWhitespace(cp)||Character.isSpaceChar(cp))break;
   start-=Character.charCount(cp);
  }
  String token=text.substring(start,end);
  if(token.indexOf('/')>=0||token.indexOf('\\')>=0||token.indexOf('@')>=0
       ||token.indexOf('_')>=0||token.startsWith("#")||token.indexOf('=')>=0
       ||(COMPACT.matcher(token).find()&&!CLOCK.matcher(token).matches()))return text;
  return text.substring(0,end)+"."+text.substring(end);
 }
}
