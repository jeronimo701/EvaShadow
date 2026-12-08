package ru.nanospora.evashadow2;

import android.content.ClipDescription;
import android.content.Context;
import java.util.UUID;

final class DictationFeedbackChecks {
 private DictationFeedbackChecks(){}
 static void run(Context c){
  String file="dictation-feedback-check-"+UUID.randomUUID();
  var p=c.getSharedPreferences(file,Context.MODE_PRIVATE);
  try{
   check(DictationFeedback.showPopups(null),"Missing settings must retain hints");
   check(DictationFeedback.showPopups(p),"Hints should be on by default");
   p.edit().putBoolean(DictationFeedback.SHOW,false).commit();
   check(!DictationFeedback.showPopups(p),"Unchecked hints must mute toast");
   p.edit().putBoolean(DictationFeedback.SHOW,true).commit();
   check(DictationFeedback.showPopups(p),"Hints must be restorable");
   p.edit().putString(DictationFeedback.SHOW,"invalid").commit();
   check(DictationFeedback.showPopups(p),"Invalid old preference must be safe");

   String draft="Первая мысль.\nВторая мысль?";
   var clip=DictationRecoveryActivity.sensitiveClip(draft);
   check(clip.getItemCount()==1&&draft.contentEquals(clip.getItemAt(0).getText()),"Draft copy changed text");
   check(clip.getDescription().hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN),"Draft is not plain text");
   check(clip.getDescription().getExtras()!=null&&
         clip.getDescription().getExtras().getBoolean(ClipDescription.EXTRA_IS_SENSITIVE),
         "Draft clipboard preview must be marked sensitive");
  }finally{c.deleteSharedPreferences(file);}
 }
 private static void check(boolean pass,String reason){if(!pass)throw new AssertionError(reason);}
}
