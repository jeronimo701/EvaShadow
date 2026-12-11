package ru.nanospora.evashadow2;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import java.text.Collator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Device-local preferred launchers. An alternate request never changes these preferences. */
final class AppAliases {
 enum Kind {
  PLAYER("Плеер"), VIDEO("Видеоплеер"), MAPS("Карты"), BROWSER("Браузер"), FILES("Файлы");
  final String label;
  Kind(String label){this.label=label;}
  String label(){return label;}
 }
 record Request(Kind kind,boolean alternate) {}
 record Candidate(String label,ComponentName component,boolean suggested) {}

 private static final Pattern ALIAS=Pattern.compile(
   "(?:открой|запусти|запустить|открыть) (?:(другой|другие) )?"
   +"(плеер|аудиоплеер|музыкальный плеер|видео[ -]?плеер|карты)"
   +"( в другом приложении| через другое приложение)?");
 private static final String OPEN_APP="(?:открой|запусти|открыть|запустить) ";
 private static final String OTHER_APP="(?: в другом приложении| через другое приложение| другим приложением)";
 private static final Pattern NEW_DEFAULT=Pattern.compile(OPEN_APP
   +"(браузер|веб[- ]браузер|файлы|файловый менеджер|диспетчер файлов|проводник)("+OTHER_APP+")?");
 private static final Pattern NEW_ALTERNATE=Pattern.compile(OPEN_APP
   +"другой (браузер|веб[- ]браузер|файловый менеджер|диспетчер файлов|проводник)");
 private final Context context;
 private final PackageManager manager;
 private final SharedPreferences preferences;

 AppAliases(Context context){
  this.context=context.getApplicationContext();
  manager=this.context.getPackageManager();
  preferences=this.context.getSharedPreferences("app_aliases",Context.MODE_PRIVATE);
 }

 static Request parse(String raw){
  if(raw==null||raw.length()>160)return null;
  String normalized=Commands.stripCourtesy(raw);
  Matcher newer=NEW_DEFAULT.matcher(normalized);
  if(newer.matches())return new Request(newKind(newer.group(1)),newer.group(2)!=null);
  newer=NEW_ALTERNATE.matcher(normalized);
  if(newer.matches())return new Request(newKind(newer.group(1)),true);
  Matcher match=ALIAS.matcher(normalized);
  if(!match.matches())return null;
  String prefix=match.group(1),alias=match.group(2),suffix=match.group(3);
  Kind kind=alias.equals("карты")?Kind.MAPS:alias.startsWith("видео")?Kind.VIDEO:Kind.PLAYER;
  if(prefix!=null && (!prefix.equals(kind==Kind.MAPS?"другие":"другой") || suffix!=null))return null;
  return new Request(kind,prefix!=null||suffix!=null);
 }

 private static Kind newKind(String noun){return noun.endsWith("браузер")?Kind.BROWSER:Kind.FILES;}

 ComponentName getDefault(Kind kind){
  try{
   String stored=preferences.getString(kind.name(),null);
   return stored==null?null:ComponentName.unflattenFromString(stored);
  }catch(RuntimeException corrupt){return null;}
 }

 void setDefault(Kind kind,ComponentName component){
  var edit=preferences.edit();
  if(component==null)edit.remove(kind.name());
  else edit.putString(kind.name(),component.flattenToString());
  edit.apply();
 }

 boolean remember(Kind kind,ComponentName component){
  if(component==null||launchIntent(component)==null)return false;
  setDefault(kind,component);
  return true;
 }

 private Intent launcher(){
  return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
 }

 static boolean usable(ActivityInfo info,String ownPackage){
  return info!=null&&info.exported&&info.enabled&&info.applicationInfo!=null&&info.applicationInfo.enabled
    &&info.packageName!=null&&!info.packageName.isBlank()&&info.name!=null&&!info.name.isBlank()
    &&!ownPackage.equals(info.packageName);
 }

 static boolean exactMatch(ActivityInfo info,ComponentName wanted,String ownPackage){
  return wanted!=null&&usable(info,ownPackage)&&wanted.getPackageName().equals(info.packageName)
    &&wanted.getClassName().equals(info.name);
 }

 private List<ResolveInfo> query(Intent request){
  try{
   List<ResolveInfo> matches=manager.queryIntentActivities(request,0);
   return matches==null?List.of():matches;
  }catch(RuntimeException unavailable){return List.of();}
 }

 private ActivityInfo enabledTarget(ComponentName wanted,Intent query){
  for(ResolveInfo result:query(query)){
   ActivityInfo info=result==null?null:result.activityInfo;
   if(exactMatch(info,wanted,context.getPackageName()))return info;
  }
  // Some OEMs expose a home-screen activity through the package launch lookup
  // but omit it from the scoped launcher query. Validate the exact target again.
  try{
   Intent launch=manager.getLaunchIntentForPackage(wanted.getPackageName());
   if(launch==null||!wanted.equals(launch.getComponent())||!Intent.ACTION_MAIN.equals(launch.getAction())
      ||!launch.hasCategory(Intent.CATEGORY_LAUNCHER))return null;
   ActivityInfo info=manager.getActivityInfo(wanted,0);
   return exactMatch(info,wanted,context.getPackageName())?info:null;
  }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){return null;}
 }

 /** Return null rather than silently switching if the configured activity is gone. */
 Intent launchIntent(ComponentName component){
  if(component==null)return null;
  Intent request=launcher().setPackage(component.getPackageName());
  if(enabledTarget(component,request)==null)return null;
  return request.setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
 }

 String selectedLabel(ComponentName wanted){
  if(wanted==null)return null;
  for(ResolveInfo result:query(launcher().setPackage(wanted.getPackageName()))){
   if(result!=null&&exactMatch(result.activityInfo,wanted,context.getPackageName()))
    return readableLabel(result);
  }
  ActivityInfo matched=enabledTarget(wanted,launcher().setPackage(wanted.getPackageName()));
  if(matched==null)return null;
  try{return cleanLabel(matched.loadLabel(manager),wanted.getPackageName());}
  catch(RuntimeException unavailable){return wanted.getPackageName();}
 }

 static String cleanLabel(CharSequence label,String fallback){
  String cleaned=label==null?"":label.toString().replaceAll("[\\p{Cntrl}]+"," ").strip();
  if(cleaned.isEmpty())return fallback;
  if(cleaned.length()>160){
   int end=Character.isHighSurrogate(cleaned.charAt(159))?159:160;
   cleaned=cleaned.substring(0,end).stripTrailing()+"…";
  }
  return cleaned;
 }

 private String readableLabel(ResolveInfo resolved){
  String fallback=resolved.activityInfo.packageName;
  try{return cleanLabel(resolved.loadLabel(manager),fallback);}
  catch(RuntimeException vendorIssue){return fallback;}
 }
 List<Candidate> candidates(Kind kind){
  Intent sample=new Intent(Intent.ACTION_VIEW);
  switch(kind){
   case PLAYER -> sample.setType("audio/*");
   case VIDEO -> sample.setType("video/*");
   case MAPS -> sample.setData(Uri.parse("geo:0,0?q=map"));
   case BROWSER, FILES -> {}
  }
  Set<String> suggestedPackages=new HashSet<>();
  if(kind==Kind.BROWSER){
   suggestedPackages.addAll(handlerPackages(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER)));
   var first=handlerPackages(webSample("https://example.com/"));
   first.retainAll(handlerPackages(webSample("https://example.org/")));
   suggestedPackages.addAll(first);
  }else if(kind==Kind.FILES){
   suggestedPackages.addAll(handlerPackages(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_FILES)));
  }else{
   suggestedPackages.addAll(handlerPackages(sample));
  }
  var found=new LinkedHashMap<ComponentName,Candidate>();
  for(ResolveInfo result:query(launcher())){
   ActivityInfo info=result==null?null:result.activityInfo;
   if(!usable(info,context.getPackageName()))continue;
   var component=new ComponentName(info.packageName,info.name);
   String label=readableLabel(result);
   boolean suggested=suggestedPackages.contains(info.packageName)||suggestion(kind,label,info.applicationInfo);
   found.putIfAbsent(component,new Candidate(label,component,suggested));
  }
  if(kind==Kind.BROWSER){
   for(String pkg:suggestedPackages){
    if(found.keySet().stream().anyMatch(component->pkg.equals(component.getPackageName())))continue;
    try{
     Intent launch=manager.getLaunchIntentForPackage(pkg);
     ComponentName component=launch==null?null:launch.getComponent();
     if(component==null||!pkg.equals(component.getPackageName()))continue;
     ActivityInfo info=enabledTarget(component,launcher().setPackage(pkg));
     if(info==null)continue;
     String label;
     try{label=cleanLabel(info.loadLabel(manager),pkg);}
     catch(RuntimeException labelUnavailable){label=pkg;}
     found.putIfAbsent(component,new Candidate(label,component,true));
    }catch(RuntimeException vendorIssue){/* Derived suggestion was not launchable. */}
   }
  }
  var ordered=new ArrayList<>(found.values());
  Collator names=Collator.getInstance(Locale.getDefault());
  ordered.sort((a,b)->{
   if(a.suggested()!=b.suggested())return a.suggested()?-1:1;
   int compare=names.compare(a.label(),b.label());
   return compare!=0?compare:a.component().flattenToString().compareTo(b.component().flattenToString());
  });
  return List.copyOf(ordered);
 }

 private static Intent webSample(String url){
  return new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE);
 }
 private Set<String> handlerPackages(Intent request){
  var packages=new HashSet<String>();
  for(ResolveInfo handler:query(request)){
   ActivityInfo activity=handler==null?null:handler.activityInfo;
   if(usable(activity,context.getPackageName()))packages.add(activity.packageName);
  }
  return packages;
 }
 private static boolean suggestion(Kind kind,String label,ApplicationInfo info){
  String words=Commands.normalize(label+" "+info.packageName);
  return switch(kind){
   case PLAYER -> info.category==ApplicationInfo.CATEGORY_AUDIO
     || words.matches(".*(?:музык|аудио|плеер|music|audio|player|vlc|aimp|poweramp|foobar).*");
   case VIDEO -> info.category==ApplicationInfo.CATEGORY_VIDEO
     || words.matches(".*(?:видео|video|vlc|mpv|mxtech|player|kodi).*");
   case MAPS -> info.category==ApplicationInfo.CATEGORY_MAPS
     || words.matches(".*(?:карты|картография|навигатор|navigation|maps|2gis|osmand|navitel).*");
   case BROWSER -> browserName(label,info.packageName);
   case FILES -> fileManagerName(label,info.packageName);
  };
 }
 private static boolean browserName(String label,String pkg){
  String name=Commands.normalize(label).replace('-',' ');
  return name.matches(".*(?<![\\p{L}\\p{N}])(?:браузер|browser)(?![\\p{L}\\p{N}]).*")
      ||name.matches("(?:google )?chrome|(?:mozilla )?firefox(?: focus)?|chromium|vivaldi|opera(?: mini| gx)?|microsoft edge|brave|samsung internet|яндекс браузер|yandex browser")
      ||pkg.matches("com\\.(?:android\\.chrome|hihonor\\.browser|huawei\\.browser|yandex\\.browser(?:\\.beta)?|opera\\.(?:browser|mini\\.native)|brave\\.browser|microsoft\\.emmx|sec\\.android\\.app\\.sbrowser)|org\\.mozilla\\.(?:firefox|fenix|focus)");
 }
 private static boolean fileManagerName(String label,String pkg){
  String name=Commands.normalize(label).replace('-',' ');
  return name.matches("(?:мои )?файлы(?: google)?|файловый менеджер|диспетчер файлов|проводник|cx проводник|(?:my )?files(?: by google)?|file (?:manager|explorer)(?: plus)?|total commander|solid explorer|mixplorer(?: silver)?|x plore")
     ||pkg.toLowerCase(Locale.ROOT).matches("com\\.(?:android\\.documentsui|google\\.android\\.documentsui|google\\.android\\.apps\\.nbu\\.files|hihonor\\.filemanager|huawei\\.hidisk|sec\\.android\\.app\\.myfiles|mi\\.android\\.globalfileexplorer|android\\.fileexplorer|cxinventor\\.file\\.explorer|alphainventor\\.filemanager|ghisler\\.android\\.totalcommander|lonelycatgames\\.xplore|mixplorer(?:\\.silver)?)|pl\\.solidexplorer2");
 }
}
