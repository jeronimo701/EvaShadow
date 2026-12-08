package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Isolated no-network UI test; the HTML fixture is synthetic and injected only by instrumentation. */
final class OnlineSearchUi {
    static void run(Instrumentation in)throws Exception{
        var c=in.getTargetContext();
        var direct=OnlineSearch.guestUrl(OnlineSearchRoute.Provider.GOOGLE_AI,"Кот & сыр \"цитата\"?");
        require(direct.toString().startsWith("https://www.google.com/search?udm=50&q="),"Wrong direct Google URL");
        require(direct.getQueryParameterNames().equals(java.util.Set.of("udm","q"))&&
            "Кот & сыр \"цитата\"?".equals(direct.getQueryParameter("q")),"Query encoding changed or split");
        require(OnlineSearch.googleEntry().toString().equals("https://www.google.com/ai"),"Wrong no-query Google fallback");
        require(OnlineSearch.guestUrl(OnlineSearchRoute.Provider.GIGACHAT,"compass").toString().equals("https://giga.chat/portal#chat"),"Wrong Giga guest entry");
        var google=OnlineSearchRoute.Provider.GOOGLE_AI;
        var giga=OnlineSearchRoute.Provider.GIGACHAT;
        for(String bad:new String[]{"https://accounts.google.com/","http://www.google.com/ai",
                "https://www.google.com.example.com/ai","https://www.google.com/search?q=normal",
                "https://evil@www.google.com/ai","https://www.google.com:444/ai","content://www.google.com/ai",
                "https://www.google.com/ai?client_id=bad&redirect_uri=https://evil.example/","https://www.google.com/%73ignin"}){
            require(!OnlineSearchPanel.allowed(google,Uri.parse(bad)),"Unsafe Google URL: "+bad);
        }
        require(OnlineSearchPanel.allowed(google,Uri.parse("https://www.google.com/ai")),"Guest AI entry blocked");
        require(OnlineSearchPanel.allowed(giga,Uri.parse("https://giga.chat/portal#chat")),"Guest chat entry blocked");
        require(!OnlineSearchPanel.allowed(giga,Uri.parse("https://giga.chat/portal#login")),"Login fragment admitted");
        require(!OnlineSearchPanel.allowed(giga,Uri.parse("https://giga.chat/portal?client_id=c&redirect_uri=example")),"OIDC login admitted");
        var settings=c.getSharedPreferences("MainActivity",android.content.Context.MODE_PRIVATE);
        boolean saved=settings.getBoolean("onlineSearchAccepted",false);
        var main=(MainActivity)in.startActivitySync(new Intent(c,MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        try{
            settings.edit().remove("onlineSearchAccepted").commit();
            submit(in,main,"Поищи, как работает компас?");
            Button enable=buttonInWindow(in,"Искать внутри Тени");
            require(enable!=null,"First in-app warning not visible");
            in.runOnMainSync(enable::performClick);
            fixture(in,main,"как работает компас?",false);
            require(settings.getBoolean("onlineSearchAccepted",false),"Consent not remembered");
            close(in,main);
            var monitor=in.addMonitor(WidgetAssistantActivity.class.getName(),null,false);
            in.runOnMainSync(()->{
                var holder=new FrameLayout(main);
                var views=ShadowWidget.buildViews(main,93431,R.layout.shadow_widget,
                    new WidgetPreferences.Options(25,DictationFairyGlyph.CLASSIC,WidgetPreferences.ASSISTANT));
                View remote=views.apply(main,holder);holder.addView(remote);
                View click=remote.findViewById(R.id.shadow_widget_primary);
                if(click==null||!click.performClick())throw new AssertionError("1x1 actual PendingIntent is not actionable");
            });
            var widget=(WidgetAssistantActivity)in.waitForMonitorWithTimeout(monitor,15000L);
            require(widget!=null&&widget.getWindow().isFloating(),"Actual widget PendingIntent did not open floating activity");
            try{
                submit(in,widget,"Загугли способ проверки компаса");
                fixture(in,widget,"способ проверки компаса",true);
                close(in,widget);
            }finally{in.runOnMainSync(widget::finishAndRemoveTask);}
        }finally{
            settings.edit().putBoolean("onlineSearchAccepted",saved).commit();
            in.runOnMainSync(main::finish);
        }
    }

    // Optional live guest smoke, with network enabled only on the synthetic emulator.
    // Opens the two public entry pages without entering an account, submitting a query, or bypassing any gate.
    static void live(Instrumentation in)throws Exception{
        var c=in.getTargetContext();
        var prefs=c.getSharedPreferences("MainActivity",android.content.Context.MODE_PRIVATE);
        boolean saved=prefs.getBoolean("onlineSearchAccepted",false);
        prefs.edit().putBoolean("onlineSearchAccepted",true).commit();
        var a=(MainActivity)in.startActivitySync(new Intent(c,MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        var field=MainActivity.class.getDeclaredField("onlinePanel");field.setAccessible(true);
        try{
            for(var provider:OnlineSearchRoute.Provider.values()){
                submit(in,a,provider==OnlineSearchRoute.Provider.GOOGLE_AI
                    ?"Спроси Google: как работает компас?" : "Спроси GigaChat: как работает компас?");
                OnlineSearchPanel p=null;
                for(int at=0;at<35&&p==null;at++){p=(OnlineSearchPanel)field.get(a);if(p==null)SystemClock.sleep(120);}
                require(p!=null,"Missing live inline panel");
                final OnlineSearchPanel panel=p;
                final WebView web=findWeb(p);
                String[] result={null,null,null};
                for(int at=0;web!=null&&at<48;at++){
                    in.runOnMainSync(()->{
                        result[0]=panel.showingStyledPage()?web.getUrl():null;
                        result[1]=panel.showingStyledPage()?web.getTitle():null;
                        var v=panel.getChildAt(2);
                        if(v instanceof TextView text)result[2]=text.getText().toString();
                    });
                    if(result[0]!=null||result[2]!=null&&result[2].contains("не загрузилась"))break;
                    SystemClock.sleep(375);
                }
                require(a.hasWindowFocus(),"Unexpected external launch");
                String origin=result[0]==null?"unrendered":Uri.parse(result[0]).getHost();
                android.util.Log.i("EvaInlineGuestQA",provider.name()+" origin="+origin+" title="+result[1]+" status="+result[2]);
                close(in,a);
            }
        }finally{
            prefs.edit().putBoolean("onlineSearchAccepted",saved).commit();
            in.runOnMainSync(a::finish);
        }
    }

    // Diagnostic only. Does not ship in the production APK; no URLs, cookie values, or query/answer text logged.
    static void diagnoseGoogleGuest(Instrumentation in)throws Exception{
        var c=in.getTargetContext();
        var prefs=c.getSharedPreferences("MainActivity",android.content.Context.MODE_PRIVATE);
        boolean saved=prefs.getBoolean("onlineSearchAccepted",false);
        prefs.edit().putBoolean("onlineSearchAccepted",true).commit();
        var a=(MainActivity)in.startActivitySync(new Intent(c,MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        var field=MainActivity.class.getDeclaredField("onlinePanel");field.setAccessible(true);
        try{
            submit(in,a,"Спроси Google: как работает компас?");
            OnlineSearchPanel p=null;
            for(int i=0;i<36&&p==null;i++){p=(OnlineSearchPanel)field.get(a);if(p==null)SystemClock.sleep(120);}
            require(p!=null,"Missing live diagnostic panel");
            final OnlineSearchPanel panel=p;
            final WebView web=findWeb(p);
            require(web!=null,"Missing live diagnostic web");
            observeGuest(in,a,panel,web,false);
            in.runOnMainSync(()->{
                web.getSettings().setDomStorageEnabled(true);
                var more=(Button)find(panel,"⋯");
                more.performClick();
            });
            Button refresh=buttonInWindow(in,"Обновить страницу");
            require(refresh!=null,"No explicit reload action");
            in.runOnMainSync(refresh::performClick);
            observeGuest(in,a,panel,web,true);
            close(in,a);
        }finally{
            prefs.edit().putBoolean("onlineSearchAccepted",saved).commit();
            in.runOnMainSync(a::finish);
        }
    }
    private static void observeGuest(Instrumentation in,MainActivity a,OnlineSearchPanel panel,WebView web,boolean dom)throws Exception{
        boolean[] shown={false}, strict={false};
        for(int i=0;i<50&&!shown[0];i++){
            in.runOnMainSync(()->shown[0]=panel.showingStyledPage());
            if(!shown[0])SystemClock.sleep(400);
        }
        // Give the provider's asynchronous response time to settle, without issuing additional requests.
        if(shown[0])SystemClock.sleep(12500);
        var reply=new LinkedBlockingQueue<String>(1);
        String probe="""
            (function(){
              const text=(document.body?.innerText||'').toLowerCase();
              const edit=!!document.querySelector('textarea,[role=textbox][contenteditable]');
              const error=['что-то пошло не так','что то пошло не так','something went wrong','please try again'].some(s=>text.includes(s));
              const captcha=!!document.querySelector('#captcha-form, iframe[src*="recaptcha"], iframe[src*="captcha"]');
              const unavailable=['ai mode is not available','ai mode isn’t available','ai mode is unavailable','режим ии недоступен'].some(s=>text.includes(s));
              return [edit,error,captcha,unavailable];
            })()
            """;
        in.runOnMainSync(()->{
            strict[0]=!CookieManager.getInstance().acceptCookie()&&!web.getSettings().getAllowFileAccess()&&web.getSettings().getDomStorageEnabled()==dom;
            if(shown[0])web.evaluateJavascript(probe,reply::offer);
        });
        var flags=shown[0]?reply.poll(4,TimeUnit.SECONDS):null;
        require(strict[0],"Diagnostic unexpectedly changed other settings");
        android.util.Log.i("EvaGuestDiff","DOM="+dom+", rendered="+shown[0]+", composer/error/challenge/unavailable="+flags);
        screenshot(in,a,dom?"guest-diagnostic-dom.png":"guest-diagnostic-stock.png");
    }
    private static void submit(Instrumentation in,MainActivity activity,String text)throws Exception{
        var field=MainActivity.class.getDeclaredField("input");field.setAccessible(true);
        var edit=(EditText)field.get(activity);
        for(int p=0;!activity.hasWindowFocus()&&p<40;p++)SystemClock.sleep(120);
        in.runOnMainSync(()->{edit.setText(text);edit.onEditorAction(EditorInfo.IME_ACTION_SEND);});
    }
    private static void fixture(Instrumentation in,MainActivity a,String expectedQuestion,boolean existing)throws Exception{
        var field=MainActivity.class.getDeclaredField("onlinePanel");field.setAccessible(true);
        OnlineSearchPanel panel=null;
        for(int p=0;p<40&&panel==null;p++){panel=(OnlineSearchPanel)field.get(a);if(panel==null)SystemClock.sleep(125);}
        require(panel!=null,"Missing inline chat panel");
        for(int p=0;!a.hasWindowFocus()&&p<35;p++)SystemClock.sleep(120);
        require(a.hasWindowFocus(),"App lost focus to another activity");
        require(find(panel,"⋯") instanceof Button,"Missing secondary page actions");
        require(find(panel,"Закрыть") instanceof Button,"Missing compact close action");
        final WebView web=findWeb(panel);
        require(web!=null,"Expected actual native WebView");
        boolean[] restricted={false};
        in.runOnMainSync(()->restricted[0]=!web.getSettings().getAllowFileAccess()&&!web.getSettings().getAllowContentAccess()
             &&!CookieManager.getInstance().acceptCookie());
        require(restricted[0],"WebView guest restrictions absent");
        require(!panel.showingStyledPage(),"Unstyled first page visible before its first visual frame");
        final OnlineSearchPanel finalPanel=panel;
        var endpoint=OnlineSearchPanel.class.getDeclaredField("initial");endpoint.setAccessible(true);
        final Uri initial=(Uri)endpoint.get(panel);
        require(initial.toString().startsWith("https://www.google.com/search?udm=50&q=")&&
             expectedQuestion.equalsIgnoreCase(initial.getQueryParameter("q")),"App or widget didn't create direct AI URL with its own question: "+initial);
        final var requests=new java.util.concurrent.atomic.AtomicInteger();
        final var fallbacks=new java.util.concurrent.atomic.AtomicInteger();
        final var directCard=new LinkedBlockingQueue<String>(1);
        in.runOnMainSync(()->{
            final String address=OnlineSearch.googleEntry().toString();
            web.stopLoading();
            var appClient=web.getWebViewClient();
            web.setWebViewClient(new android.webkit.WebViewClient(){
                @Override public android.webkit.WebResourceResponse shouldInterceptRequest(WebView v,android.webkit.WebResourceRequest r){
                    if(r.isForMainFrame()&&initial.toString().equals(r.getUrl().toString())){
                        requests.incrementAndGet();
                        String html="<!doctype html><meta charset=utf-8><title>Fixture AI Answer</title><main><p id=ai>Режим ИИ: тестовый ответ.</p></main>";
                        return new android.webkit.WebResourceResponse("text/html","UTF-8",new java.io.ByteArrayInputStream(html.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                    }
                    if(r.isForMainFrame()&&address.equals(r.getUrl().toString())){
                        fallbacks.incrementAndGet();
                        String html="""
                            <!doctype html><meta charset=utf-8><html style='background:#fff;color:#000'><body style='background:#fff;color:#000'>
                            <header><a id=googlelogo aria-label="Google" href="/">Google</a><button id=history aria-label="История поиска">⌚</button><a id=login href="https://accounts.google.com/ServiceLogin">Войти</a></header>
                            <nav id=top_nav><a href="/search?udm=50">Режим ИИ</a><a id=cats href="/search?tbm=map">Карты</a><a href="/search?tbm=shop">Покупки</a><button role=tab>Авиа</button></nav>
                            <main><p id=answer>Тестовая страница, не ответ Google.</p><a id=source href="/search?q=link">Картинки</a>
                            <form id=editor onsubmit="window.didSubmit=true;return false"><input id=ordinary placeholder="Поиск"></form></main>
                            <script>
                            setTimeout(()=>{
                              let e=document.createElement('textarea'); e.id='draft';e.placeholder='Задайте вопрос';
                              e.value=START_VALUE; e.addEventListener('input',()=>window.didInput=true);
                              document.getElementById('editor').append(e); e.focus();
                            },650);
                            </script></body></html>
                            """.replace("START_VALUE",existing?"'не затирать ручной ввод'":"''");
                        return new android.webkit.WebResourceResponse("text/html","UTF-8",new java.io.ByteArrayInputStream(html.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                    }
                    return appClient.shouldInterceptRequest(v,r);
                }
                @Override public boolean shouldOverrideUrlLoading(WebView v,android.webkit.WebResourceRequest r){return appClient.shouldOverrideUrlLoading(v,r);}
                @Override public void onPageStarted(WebView v,String u,android.graphics.Bitmap i){appClient.onPageStarted(v,u,i);}
                @Override public void onPageCommitVisible(WebView v,String u){if(address.equals(u)||initial.toString().equals(u))appClient.onPageCommitVisible(v,u);}
                @Override public void onPageFinished(WebView v,String u){if(address.equals(u)||initial.toString().equals(u))appClient.onPageFinished(v,u);}
                @Override public void onReceivedError(WebView v,android.webkit.WebResourceRequest r,android.webkit.WebResourceError e){if(address.equals(r.getUrl().toString()))appClient.onReceivedError(v,r,e);}
                @Override public void onReceivedHttpError(WebView v,android.webkit.WebResourceRequest r,android.webkit.WebResourceResponse e){if(address.equals(r.getUrl().toString()))appClient.onReceivedHttpError(v,r,e);}
            });
            web.loadUrl(initial.toString());
        });
        String title=null;
        for(int p=0;p<65;p++){
            in.runOnMainSync(()->directCard.offer(web.getTitle()==null?"":web.getTitle()));
            title=directCard.poll(2,TimeUnit.SECONDS);
            if("Fixture AI Answer".equals(title))break;
            SystemClock.sleep(120);
        }
        require("Fixture AI Answer".equals(title)&&requests.get()==1&&fallbacks.get()==0&&a.hasWindowFocus(),
            "Direct AI request wasn't handled exactly once inside this app/widget");
        var more=(Button)find(finalPanel,"⋯");
        in.runOnMainSync(more::performClick);
        Button reload=buttonInWindow(in,"Обновить страницу");
        require(reload!=null&&reload.getBackground() instanceof android.graphics.drawable.RippleDrawable,
            "Themed overflow action unavailable");
        require(requests.get()==1,"Opening overflow triggered unintended request");
        in.waitForIdleSync();SystemClock.sleep(300);
        screenshot(in,a,a instanceof WidgetAssistantActivity?"inline-guest-widget-menu.png":"inline-guest-main-menu.png");
        in.runOnMainSync(reload::performClick);
        for(int p=0;p<65&&requests.get()<2;p++)SystemClock.sleep(120);
        require(requests.get()==2&&fallbacks.get()==0,"Explicit refresh didn't repeat only the current AI page");
        in.waitForIdleSync();SystemClock.sleep(220);
        // Exercise the identical production rejection callback with a synthetic browser navigation,
        // never follow the URL and never open or authenticate in an outside browser.
        in.runOnMainSync(()->{
            Uri blocked=Uri.parse(existing?"https://accounts.google.com/ServiceLogin":"https://www.google.com/search?q=ordinary");
            boolean handled=web.getWebViewClient().shouldOverrideUrlLoading(web,new android.webkit.WebResourceRequest(){
                public Uri getUrl(){return blocked;}
                public boolean isForMainFrame(){return true;}
                public boolean isRedirect(){return true;}
                public boolean hasGesture(){return false;}
                public String getMethod(){return "GET";}
                public java.util.Map<String,String> getRequestHeaders(){return java.util.Map.of();}
            });
            if(!handled)throw new AssertionError("Blocked online route escaped the in-app gate");
            var click=find(finalPanel,"Открыть ИИ-режим");
            if(click==null||click.getVisibility()!=View.VISIBLE||!click.performClick())
                throw new AssertionError("Explicit no-query fallback unavailable after rejecting direct mode");
        });
        require(!OnlineSearch.googleEntry().toString().contains("?"),"Fallback silently re-sends query");
        boolean[] ready={false};
        for(int p=0;p<90&&!ready[0];p++){
            in.runOnMainSync(()->ready[0]=finalPanel.showingStyledPage());
            if(!ready[0])SystemClock.sleep(120);
        }
        for(int p=0;!a.hasWindowFocus()&&p<40;p++)SystemClock.sleep(120);
        require(ready[0]&&a.hasWindowFocus()&&requests.get()==2&&fallbacks.get()==1,
            "Fallback conditions failed: styled="+ready[0]+", focus="+a.hasWindowFocus()+", direct="+requests.get()+", fallback="+fallbacks.get()+"");
        // This fixture-only inspection does not read actual provider DOM or any form.
        var color=new LinkedBlockingQueue<String>(1);
        in.runOnMainSync(()->web.evaluateJavascript("getComputedStyle(document.body).backgroundColor",color::offer));
        String actual=color.poll(5,TimeUnit.SECONDS);
        require(actual!=null&&actual.contains("33, 24, 47"),"Expected purple fixture surface, got "+actual);
        var result=new LinkedBlockingQueue<String>(1);
        String check="(()=>{let e=document.querySelector('#draft');return e?JSON.stringify([e.value,Boolean(window.didInput),Boolean(window.didSubmit),getComputedStyle(document.querySelector('#login')).display,getComputedStyle(document.querySelector('#cats')).display,getComputedStyle(document.querySelector('#source')).display,document.querySelector('#ordinary').value,getComputedStyle(document.querySelector('#googlelogo')).display,getComputedStyle(document.querySelector('#history')).display]):null})()";
        org.json.JSONArray report=null;
        for(int p=0;p<35;p++){
            in.runOnMainSync(()->web.evaluateJavascript(check,result::offer));
            var status=result.poll(3,TimeUnit.SECONDS);
            if(status!=null&&status.startsWith("\"")){
                report=new org.json.JSONArray((String)new org.json.JSONTokener(status).nextValue());
                if("none".equals(report.getString(3)))break;
            }
            SystemClock.sleep(160);
        }
        require(report!=null,"Late field did not arrive");
        String expected=existing?"не затирать ручной ввод":expectedQuestion;
        require(expected.equalsIgnoreCase(report.getString(0)),"Incorrect draft or manual text overwritten: "+report.getString(0));
        require(report.getBoolean(1)!=existing&&!report.getBoolean(2),"Unexpected form submit or no input event");
        require("none".equals(report.getString(3))&&"none".equals(report.getString(4))&&!"none".equals(report.getString(5)),
            "Search chrome not hidden or answer link incorrectly hidden");
        require(report.getString(6).isEmpty(),"Ordinary input changed");
        require("none".equals(report.getString(7))&&"none".equals(report.getString(8)),"Google header-only logo/history not hidden");
        // Execute the same production helper with injection-like Unicode as inert text, never JS.
        if(!existing){
            String sample="Кот \"ї\" \\ </script> — 東京 😺";
            String prep="(()=>{let e=document.querySelector('#draft');e.value='';e.blur();return true})()";
            result.clear();
            in.runOnMainSync(()->web.evaluateJavascript(prep,result::offer));
            require("true".equals(result.poll(3,TimeUnit.SECONDS)),"Unable to prepare textual fixture");
            in.runOnMainSync(()->web.evaluateJavascript(GoogleGuestComposer.script(sample),result::offer));
            require("\"filled\"".equals(result.poll(3,TimeUnit.SECONDS)),"Unicode draft not inserted");
            in.runOnMainSync(()->web.evaluateJavascript("document.querySelector('#draft').value",result::offer));
            String encoded=result.poll(3,TimeUnit.SECONDS);
            require(encoded!=null&&sample.equals(new org.json.JSONTokener(encoded).nextValue()),"Unicode question was transformed");
            result.clear();
            in.runOnMainSync(()->web.evaluateJavascript("(()=>{document.querySelector('#draft').value='';let p=document.createElement('input');p.type='password';document.querySelector('main').append(p);return true})()",result::offer));
            require("true".equals(result.poll(3,TimeUnit.SECONDS)),"Unable to prepare auth fixture");
            in.runOnMainSync(()->web.evaluateJavascript(GoogleGuestComposer.script(sample),result::offer));
            require("\"skip\"".equals(result.poll(3,TimeUnit.SECONDS)),"Auth page fixture not blocked");
        }
        screenshot(in,a,a instanceof WidgetAssistantActivity?"inline-guest-widget.png":"inline-guest-main.png");
    }
    private static void screenshot(Instrumentation in,MainActivity a,String filename)throws Exception{
        var image=in.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot();
        var out=a.getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES);
        if(image!=null&&out!=null){
            try(var stream=new java.io.FileOutputStream(new java.io.File(out,filename))){
                image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,stream);
            }finally{image.recycle();}
        }
    }
    private static void close(Instrumentation in,MainActivity a)throws Exception{
        var field=MainActivity.class.getDeclaredField("onlinePanel");field.setAccessible(true);
        var panel=(OnlineSearchPanel)field.get(a);
        var b=(Button)find(panel,"Закрыть");
        require(b!=null,"Missing close button");in.runOnMainSync(b::performClick);
        require(field.get(a)==null,"Close did not destroy inline WebView");
    }
    private static Button buttonInWindow(Instrumentation in,String text){
        Button[] out={null};
        for(int i=0;i<35&&out[0]==null;i++){
            in.runOnMainSync(()->{
                for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                    View match=find(root,text);if(match instanceof Button button){out[0]=button;break;}
                }
            });
            if(out[0]==null)SystemClock.sleep(120);
        }
        return out[0];
    }
    private static View find(View view,String text){
        if(view instanceof TextView label&&text.contentEquals(label.getText()))return view;
        if(view instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){
            View child=find(g.getChildAt(i),text);if(child!=null)return child;
        }
        return null;
    }
    private static WebView findWeb(View view){
        if(view instanceof WebView web)return web;
        if(view instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){
            WebView child=findWeb(g.getChildAt(i));if(child!=null)return child;
        }
        return null;
    }
    private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}

