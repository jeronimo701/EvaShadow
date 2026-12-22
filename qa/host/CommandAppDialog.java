package ru.nanospora.evashadow2;
class CommandAppDialog {
 record Action(String name,boolean primary,Runnable action){}
 static void showContent(android.app.Activity a,String title,String detail,java.util.List<?> labels,android.view.View v,boolean enabled,Action... actions){}
 static int dp(android.app.Activity a,int n){return n;}
}
