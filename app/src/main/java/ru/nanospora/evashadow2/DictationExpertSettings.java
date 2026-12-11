package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;

/** Expert rules are independent from personal TXT, masking and stop modes. */
final class DictationExpertSettings {
 private static final String PREFS="dictation_expert_rules";
 private static final String SMART="smart_edges", PERIOD="finish_period";
 private static final int INK=0xfff6edff, MUTED=0xffc8b8d8;
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
 private static boolean flag(SharedPreferences p,String key,boolean fallback){
  try{return p.getBoolean(key,fallback);}catch(ClassCastException bad){return fallback;}
 }
 static DictationExpertRules load(Context c){
  var p=prefs(c);
  var defaults=DictationExpertRules.defaults();
  return new DictationExpertRules(flag(p,SMART,defaults.smartSpacing()),flag(p,PERIOD,defaults.finalPeriod()));
 }
 private static CheckBox option(Activity a,String title,boolean checked){
  var row=new CheckBox(a);row.setText(title);row.setChecked(checked);row.setTextColor(INK);
  row.setTextSize(15);row.setButtonTintList(ColorStateList.valueOf(0xffe6ceff));
  row.setMinHeight(CommandAppDialog.dp(a,46));
  return row;
 }
 private static String visible(String text){
  return text.replace(" ","␣").replace("\n","↵\n");
 }
 static void show(Activity a){
  var existing=load(a);
  var panel=new LinearLayout(a);panel.setOrientation(LinearLayout.VERTICAL);
  var smart=option(a,"Автопробел на границе вставки",existing.smartSpacing());
  panel.addView(smart);
  panel.addView(CommandAppDialog.text(a,"Выключи, чтобы вставлять ровно распознанный фрагмент без новых пробелов вокруг него.",14,MUTED));
  var period=option(a,"Добавлять точку в конце",existing.finalPeriod());
  panel.addView(period);
  panel.addView(CommandAppDialog.text(a,
      "Только для готовой записи при удержании или в режиме «Вставлять всё после остановки». Уже вставленные части не меняются.",14,MUTED));
  var sample=new EditText(a);
  sample.setSingleLine(false);sample.setMinLines(2);sample.setMaxLines(3);sample.setTextColor(INK);
  sample.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
  sample.setText("Да, поэтому надо проверить");
  sample.setContentDescription("Пробный фрагмент");
  sample.setHint("Пробный фрагмент");sample.setHintTextColor(MUTED);
  panel.addView(sample);
  var preview=CommandAppDialog.text(a,"",15,INK);
  preview.setPadding(0,CommandAppDialog.dp(a,8),0,CommandAppDialog.dp(a,10));
  panel.addView(preview);
  Runnable paint=()->{
   var rules=new DictationExpertRules(smart.isChecked(),period.isChecked());
   String field="Окна ввода.", raw=sample.getText().toString();
   String formatted=rules.finish(raw,true);
   String before=field+raw, after=field+(rules.spaceBetween(field,formatted)?" ":"")+formatted;
   preview.setText("␣ обозначает пробел\nДо: "+visible(before)+"\nПосле: "+visible(after));
  };
  smart.setOnCheckedChangeListener((v,n)->paint.run());
  period.setOnCheckedChangeListener((v,n)->paint.run());
  sample.addTextChangedListener(new TextWatcher(){
   public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   public void onTextChanged(CharSequence s,int start,int before,int count){paint.run();}
   public void afterTextChanged(Editable s){}
  });
  panel.setFocusableInTouchMode(true);panel.requestFocus();
  paint.run();
  CommandAppDialog.showContent(a,"Экспертные правила",
      "Эти параметры меняют только готовый текст диктовки, а не работу модели или личный словарь.",
      List.of(),panel,true,
      new CommandAppDialog.Action("По умолчанию",false,()->{
         var defaults=DictationExpertRules.defaults();
         smart.setChecked(defaults.smartSpacing());period.setChecked(defaults.finalPeriod());paint.run();
      },false),
      new CommandAppDialog.Action("Сохранить",true,()->{
         prefs(a).edit().putBoolean(SMART,smart.isChecked()).putBoolean(PERIOD,period.isChecked()).apply();
         DictationDictionaryUi.show(a);
      }));
 }
}
