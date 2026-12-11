package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.net.http.SslError;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayInputStream;
import java.util.Locale;
import java.util.Set;

/** Untrusted guest pages, kept inside the current assistant window without an external launch. */
final class OnlineSearchPanel extends LinearLayout {
    static final int PAPER=0xff21182f;
    private static final Set<String> GOOGLE_HOSTS=Set.of("www.google.com","google.com");
    private static final Set<String> GIGA_HOSTS=Set.of("giga.chat");
    private static final String HOLD="Открываю гостевую страницу…";
    private static final String GUEST_ONLY="Эта страница недоступна без входа. Тень не открывает страницы входа и не передаёт данные аккаунта.";
    // Styling only, on exact provider pages; no credential/form access or page data returned to the app.
    private static final String DARK_STYLE="""
        (function() {
          if (!document.documentElement || !document.body) return false;
          document.documentElement.style.setProperty("background-color","#21182f","important");
          document.documentElement.style.setProperty("color-scheme","dark");
          if (document.body) {
            document.body.style.setProperty("background-color","#21182f","important");
            document.body.style.setProperty("color","#f7eeff");
          }
          return true;
        })()
        """;

    private final String question;
    private Button copy,fallback;
    private boolean prefillDelivered,prefillResolved;
    private volatile boolean googleFallback,clearFallbackHistory;
    private android.widget.PopupWindow overflow;
    private int prefillTicket=-1;

    private final Activity host;
    private final OnlineSearchRoute.Provider provider;
    private final Uri initial;
    private final TextView prompt,message;
    private WebView web;
    private GoogleGuestProfile guestProfile;
    private FrameLayout browserFrame;
    private View cover;
    private boolean closed,failed;
    private int navigation;

    OnlineSearchPanel(Activity app,OnlineSearchRoute.Provider chosen,String question,Runnable dismiss) {
        super(app);
        host=app;provider=chosen;this.question=question;initial=OnlineSearch.guestUrl(chosen,question);
        setOrientation(VERTICAL);
        setPadding(dp(10),dp(10),dp(10),dp(7));
        var skin=new GradientDrawable();skin.setColor(PAPER);skin.setCornerRadius(dp(18));setBackground(skin);
        var upper=new LinearLayout(app);upper.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView title=label(chosen.label,18);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        upper.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        var more=small(upper,"⋯",()->{});
        more.setContentDescription("Действия страницы");
        more.setOnClickListener(this::showPageMenu);
        small(upper,"Закрыть",dismiss);
        addView(upper,new LinearLayout.LayoutParams(-1,-2));
        prompt=label(question,14);prompt.setMaxLines(2);prompt.setEllipsize(android.text.TextUtils.TruncateAt.END);
        addView(prompt,new LinearLayout.LayoutParams(-1,-2));
        message=label(HOLD,13);message.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(message,new LinearLayout.LayoutParams(-1,-2));
        var actions=new LinearLayout(app);addView(actions,new LinearLayout.LayoutParams(-1,-2));
        copy=small(actions,"Скопировать вопрос",()->{
            note(OnlineSearch.copyQuery(host,question)
                ?"Скопировала. Вставь вопрос в поле на странице."
                :"Не удалось скопировать вопрос.");
        });
        if(chosen==OnlineSearchRoute.Provider.GOOGLE_AI){
            copy.setVisibility(GONE);
            fallback=small(actions,"Открыть ИИ-режим",this::openGoogleFallback);
            fallback.setVisibility(GONE);
        }
        try {
            var dark=new ContextThemeWrapper(app,android.R.style.Theme_Material_NoActionBar);
            web=new WebView(dark);
            if(chosen==OnlineSearchRoute.Provider.GOOGLE_AI)guestProfile=GoogleGuestProfile.bind(web);
            configure();
            // The dark plate underneath stays visible until a styled frame can be displayed.
            browserFrame=new FrameLayout(app);
            browserFrame.addView(web,new FrameLayout.LayoutParams(-1,-1));
            cover=new View(app);cover.setBackgroundColor(PAPER);cover.setClickable(true);
            cover.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            browserFrame.addView(cover,new FrameLayout.LayoutParams(-1,-1));
            addView(browserFrame,new LinearLayout.LayoutParams(-1,0,1f));
            load();
        }catch(RuntimeException unavailable){
            note("Встроенный просмотр недоступен. Можно открыть публичную страницу кнопкой браузера.");
            disposeWeb();
        }
    }

    void fitHeight(int pixels){
        if(pixels<=0)return;
        int lines=pixels<dp(300)?1:2;
        if(prompt.getMaxLines()!=lines)prompt.setMaxLines(lines);
        int visible=pixels<dp(190)?GONE:VISIBLE;
        if(prompt.getVisibility()!=visible)prompt.setVisibility(visible);
        int statusLines=pixels<dp(270)?2:3;
        if(message.getMaxLines()!=statusLines)message.setMaxLines(statusLines);
    }

    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private TextView label(String line,int sp){
        var view=new TextView(getContext());view.setText(line);view.setTextSize(sp);view.setTextColor(MainActivity.FG);
        view.setPadding(dp(3),dp(2),dp(3),dp(4));return view;
    }
    private Button small(LinearLayout row,String name,Runnable click){
        var b=new Button(getContext());b.setAllCaps(false);b.setText(name);
        b.setMinWidth(dp(46));b.setMinimumWidth(dp(46));b.setMinHeight(dp(46));b.setMinimumHeight(dp(46));
        b.setPadding(dp(13),0,dp(13),0);b.setTextColor(MainActivity.ACCENT);
        var fill=new GradientDrawable();fill.setColor(0xff352644);fill.setStroke(dp(1),0xff59436d);
        fill.setCornerRadius(dp(24));b.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x33eacbff),fill,null));
        b.setElevation(0f);b.setStateListAnimator(null);
        b.setOnClickListener(v->click.run());
        var lp=new LinearLayout.LayoutParams(-2,-2);lp.setMargins(dp(2),dp(2),dp(3),dp(3));
        row.addView(b,lp);return b;
    }

    private void showPageMenu(View anchor){
        if(overflow!=null)overflow.dismiss();
        var menu=new LinearLayout(getContext());menu.setOrientation(VERTICAL);
        menu.setPadding(dp(9),dp(8),dp(9),dp(8));
        var skin=new GradientDrawable();skin.setColor(0xff291d36);skin.setCornerRadius(dp(20));skin.setStroke(dp(1),0xff59436d);
        menu.setBackground(skin);
        overflow=new android.widget.PopupWindow(menu,Math.min(dp(262),getResources().getDisplayMetrics().widthPixels-dp(20)),-2,true);
        overflow.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        overflow.setElevation(dp(9));overflow.setOutsideTouchable(true);
        var popup=overflow;
        popup.setOnDismissListener(()->{if(overflow==popup)overflow=null;});
        if(web!=null)pageMenuAction(menu,"Обновить страницу",this::refresh);
        if(canGoBack())pageMenuAction(menu,"Назад по странице",this::goBack);
        if(isDirectGoogle())pageMenuAction(menu,"Открыть ИИ-режим",this::openGoogleFallback);
        pageMenuAction(menu,"Открыть в браузере",()->OnlineSearch.explicitBrowser(host,
            provider==OnlineSearchRoute.Provider.GOOGLE_AI?OnlineSearch.googleEntry():initial,this::note));
        popup.showAsDropDown(anchor,0,dp(5),android.view.Gravity.END);
    }

    private void pageMenuAction(LinearLayout menu,String title,Runnable run){
        Button b=small(menu,title,()->{
            if(overflow!=null)overflow.dismiss();
            run.run();
        });
        var lp=(LinearLayout.LayoutParams)b.getLayoutParams();lp.width=-1;b.setLayoutParams(lp);
        b.setGravity(android.view.Gravity.CENTER_VERTICAL|android.view.Gravity.START);
    }

    private void refresh(){
        if(closed||web==null)return;
        Uri last=web.getUrl()==null?null:Uri.parse(web.getUrl());
        Uri target=last!=null&&permitted(last)?last:(googleFallback?OnlineSearch.googleEntry():initial);
        if(!permitted(target))return;
        if(fallback!=null)fallback.setVisibility(GONE);
        navigation++;failed=false;visible(false);note(HOLD);
        if(last!=null&&last.equals(target)){web.reload();}
        else{web.stopLoading();web.loadUrl(target.toString());}
    }

    private boolean isDirectGoogle(){
        return provider==OnlineSearchRoute.Provider.GOOGLE_AI&&!googleFallback;
    }

    private static boolean directRoute(Uri url){
        return "/search".equals(url.getPath())&&"50".equals(url.getQueryParameter("udm"));
    }

    private boolean staleDirect(Uri url){return googleFallback&&clearFallbackHistory&&initial.equals(url);}
    private boolean permitted(Uri url){
        if(!allowed(provider,url))return false;
        // A provider redirect cannot silently change the direct route into ordinary search or resend
        // the original query after the user deliberately opens the no-query fallback.
        if(isDirectGoogle())return directRoute(url);
        return !staleDirect(url);
    }

    private void openGoogleFallback(){
        if(!isDirectGoogle()||web==null)return;
        googleFallback=true;clearFallbackHistory=true;
        fallback.setVisibility(GONE);copy.setVisibility(VISIBLE);
        navigation++;failed=false;visible(false);note(HOLD);
        web.stopLoading();
        web.loadUrl(OnlineSearch.googleEntry().toString());
    }

    private static final String GOOGLE_DIRECT_STATUS="""
        (function() {
          if(document.querySelector('form#captcha-form, iframe[src*="recaptcha"], iframe[src*="captcha"], input[type="password"]'))
            return 'gate';
          const selected=document.querySelector('[aria-selected=true],[aria-current=page]');
          if(selected && ['all','все','images','картинки','videos','видео','news','новости'].includes(selected.textContent.trim().toLowerCase()))
            return 'other';
          return 'unknown';
        })()
        """;

    private void observeDirectPage(WebView view,int ticket,int attempt){
        if(closed||failed||web!=view||navigation!=ticket||!isDirectGoogle())return;
        view.evaluateJavascript(GOOGLE_DIRECT_STATUS,result->{
            if(closed||failed||web!=view||navigation!=ticket||!isDirectGoogle())return;
            if("\"gate\"".equals(result)||"\"other\"".equals(result)){
                fail("Прямой ответ в ИИ-режиме не открылся без входа.");
                return;
            }
            view.evaluateJavascript(GoogleGuestComposer.script(""),null);
            if(attempt<7)view.postDelayed(()->observeDirectPage(view,ticket,attempt+1),500);
        });
    }

    private void fillGuestQuestion(WebView view,int ticket,int attempt){
        if(closed||failed||web!=view||navigation!=ticket||view.getUrl()==null
            ||!GoogleGuestComposer.allowed(Uri.parse(view.getUrl())))return;
        final boolean tryFill=!prefillResolved;
        view.evaluateJavascript(GoogleGuestComposer.script(tryFill?question:""),result->{
            if(closed||failed||web!=view||navigation!=ticket)return;
            if("\"filled\"".equals(result)){
                prefillDelivered=true;prefillResolved=true;
                copy.setVisibility(GONE);
                note("Вопрос в поле. Проверь и отправь его в Google AI Mode.");
            }else if(tryFill&&"\"retained\"".equals(result)){
                prefillResolved=true;
                note("Поле оставила без изменений.");
            }else if(!prefillResolved&&attempt<14){
                view.postDelayed(()->fillGuestQuestion(view,ticket,attempt+1),375L);
            }else if(!prefillResolved){
                copy.setVisibility(VISIBLE);
                note("Если вопрос не появился, скопируй и вставь его в поле Google AI Mode.");
            }
        });
    }
    private void configure(){
        web.setBackgroundColor(PAPER);
        web.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        web.setSaveEnabled(false);
        var settings=web.getSettings();
        settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setJavaScriptEnabled(true); // Required for provider UI, no native bridge.
        settings.setJavaScriptCanOpenWindowsAutomatically(false);settings.setSupportMultipleWindows(false);
        settings.setDomStorageEnabled(false);settings.setGeolocationEnabled(false);settings.setSaveFormData(false);
        settings.setSafeBrowsingEnabled(true);
        settings.setAlgorithmicDarkeningAllowed(true);
        if(guestProfile==null){
            CookieManager cookies=CookieManager.getInstance();
            cookies.setAcceptCookie(false);cookies.setAcceptThirdPartyCookies(web,false);
        }else{
            settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        }
        web.setDownloadListener((u,agent,content,format,len)->note("Загрузка файлов в гостевой панели отключена."));
        web.setOnTouchListener((v,e)->{if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(e.getActionMasked()!=android.view.MotionEvent.ACTION_UP
            &&e.getActionMasked()!=android.view.MotionEvent.ACTION_CANCEL);return false;});
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onPermissionRequest(PermissionRequest asked){asked.deny();}
            @Override public boolean onShowFileChooser(WebView view,android.webkit.ValueCallback<Uri[]> cb,FileChooserParams params){
                cb.onReceiveValue(null);return true;
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){
                Uri uri=request.getUrl();
                if(request.isForMainFrame()&&staleDirect(uri))return true;
                if(request.isForMainFrame()&&!permitted(uri)){
                    reject(uri);return true;
                }
                // Refuse cross-origin frames that directly navigate to an account flow.
                return !request.isForMainFrame()&&login(uri);
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){
                var uri=request.getUrl();
                if((request.isForMainFrame()&&!permitted(uri))||login(uri)){
                    if(request.isForMainFrame()&&!staleDirect(uri))view.post(()->{if(!closed&&!staleDirect(uri))reject(uri);});
                    return new WebResourceResponse("text/plain","utf-8",403,"Forbidden",java.util.Map.of(),new ByteArrayInputStream(new byte[0]));
                }
                return null;
            }
            @Override public void onPageStarted(WebView view,String url,android.graphics.Bitmap icon){
                if(staleDirect(Uri.parse(url)))return;
                navigation++;failed=false;
                if(!permitted(Uri.parse(url))){fail(GUEST_ONLY);return;}
                visible(false);note(HOLD);
            }
            @Override public void onPageCommitVisible(WebView view,String url){displayGuest(view,url);}
            @Override public void onPageFinished(WebView view,String url){displayGuest(view,url);}
            @Override public void onReceivedError(WebView view,WebResourceRequest request,WebResourceError error){
                if(request.isForMainFrame()&&!staleDirect(request.getUrl())&&(view.getUrl()==null||request.getUrl().toString().equals(view.getUrl())))fail("Страница не загрузилась. Проверь интернет или открой публичную страницу кнопкой браузера.");
            }
            @Override public void onReceivedHttpError(WebView view,WebResourceRequest req,WebResourceResponse error){
                if(req.isForMainFrame()&&!staleDirect(req.getUrl())&&error.getStatusCode()>=400)
                    fail(error.getStatusCode()==401||error.getStatusCode()==403?GUEST_ONLY:"Сайт не открыл гостевую страницу.");
            }
            @Override public void onReceivedSslError(WebView view,SslErrorHandler handler,SslError error){
                handler.cancel();fail("Защищённое соединение не удалось проверить. Тень не продолжит загрузку.");
            }
            @Override public boolean onRenderProcessGone(WebView view,RenderProcessGoneDetail detail){
                if(web==view){disposeWeb();note("Встроенный просмотр остановился. Открой поиск заново.");}
                return true;
            }
        });
    }

    private void displayGuest(WebView view,String url){
        if(closed||failed||web!=view||showingStyledPage()||!url.equals(view.getUrl())||!permitted(Uri.parse(url)))return;
        final int ticket=navigation;
        view.evaluateJavascript(DARK_STYLE,applied->{
            if(closed||failed||web!=view||navigation!=ticket||!"true".equals(applied))return;
            Runnable reveal=()->{
                if(closed||failed||web!=view||navigation!=ticket||showingStyledPage()||!url.equals(view.getUrl()))return;
                visible(true);
                if(isDirectGoogle()){
                    note("Запрос передан в Google AI Mode.");
                    observeDirectPage(view,navigation,0);
                }else if(provider==OnlineSearchRoute.Provider.GOOGLE_AI){
                    if(clearFallbackHistory){view.clearHistory();clearFallbackHistory=false;}
                    note(prefillDelivered?"Google AI Mode":"Ищу поле для вопроса в Google AI Mode…");
                    if(prefillTicket!=navigation){
                        prefillTicket=navigation;
                        fillGuestQuestion(view,navigation,0);
                    }
                }else{
                    note("Выбери «Попробовать GigaChat без входа», если доступно.");
                }
            };
            view.postVisualStateCallback(ticket,new WebView.VisualStateCallback(){
                @Override public void onComplete(long id){reveal.run();}
            });
            // The dark stylesheet was committed; some embedded widget surfaces suppress the
            // compositor callback while losing focus to their action menu.
            view.postDelayed(reveal,450L);
        });
    }

    static boolean allowed(OnlineSearchRoute.Provider mode,Uri uri){
        if(!"https".equals(uri.getScheme())||uri.getUserInfo()!=null||(uri.getPort()!=-1&&uri.getPort()!=443)||login(uri))
            return false;
        String name=uri.getHost();
        if(name==null)return false;
        String checked=name.toLowerCase(Locale.ROOT);
        if(mode==OnlineSearchRoute.Provider.GIGACHAT)return GIGA_HOSTS.contains(checked);
        if(!GOOGLE_HOSTS.contains(checked))return false;
        String path=uri.getPath();
        if("/ai".equals(path)||"/ai/".equals(path)||"/aimode".equals(path)||"/aimode/".equals(path))return true;
        return ("/search".equals(path)&&"50".equals(uri.getQueryParameter("udm")))
            || ("/webhp".equals(path)&&"11".equals(uri.getQueryParameter("aep")));
    }
    static boolean login(Uri uri){
        String hostname=uri.getHost();
        if(hostname!=null){
            String h=hostname.toLowerCase(Locale.ROOT);
            if(h.equals("accounts.google.com")||h.equals("id.sber.ru")||h.equals("sberid.sber.ru")
                ||h.startsWith("login.")||h.startsWith("auth."))return true;
        }
        String p=uri.getPath(), f=uri.getFragment();
        if(loginPath(p)||loginPath(f))return true;
        if(!uri.isHierarchical())return false;
        var query=uri.getQueryParameterNames();
        return query.contains("client_id")&&(query.contains("redirect_uri")||query.contains("code_challenge")||query.contains("response_type"));
    }
    private static boolean loginPath(String path){
        if(path==null)return false;
        for(String segment:path.toLowerCase(Locale.ROOT).split("[/#?;]")){
            if(Set.of("login","signin","sign-in","signup","register","auth","oauth","oauth2","authorize","account","accounts","sberid").contains(segment))return true;
        }
        return false;
    }

    private void load(){if(allowed(provider,initial))web.loadUrl(initial.toString());else fail(GUEST_ONLY);}
    private void visible(boolean shown){
        if(web==null)return;
        if(cover!=null)cover.setVisibility(shown?GONE:VISIBLE);
        web.setImportantForAccessibility(shown?IMPORTANT_FOR_ACCESSIBILITY_AUTO:IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }
    boolean showingStyledPage(){return cover!=null&&cover.getVisibility()==GONE;}
    private void note(String text){if(!closed)message.setText(text);}
    private void reject(Uri uri){
        if(isDirectGoogle()){fail("Прямой ответ в ИИ-режиме недоступен. Можно открыть гостевую страницу.");return;}
        if(login(uri)){fail(GUEST_ONLY);return;}
        note("Ссылка ведёт за пределы гостевого просмотра. Из Тени она не открылась.");
    }
    private void fail(String text){
        if(closed)return;
        failed=true;navigation++;visible(false);
        if(web!=null)web.stopLoading();
        if(isDirectGoogle()&&fallback!=null)fallback.setVisibility(VISIBLE);
        note(text);
    }
    private boolean canGoBack(){
        if(web==null||clearFallbackHistory||!web.canGoBack())return false;
        var history=web.copyBackForwardList();
        return history.getCurrentIndex()>0&&permitted(Uri.parse(history.getItemAtIndex(history.getCurrentIndex()-1).getUrl()));
    }
    boolean goBack(){
        if(!canGoBack())return false;
        web.goBack();return true;
    }
    private void disposeWeb(){
        var shutting=web;web=null;
        var guest=guestProfile;guestProfile=null;
        if(shutting==null)return;
        if(browserFrame!=null){browserFrame.removeView(shutting);removeView(browserFrame);browserFrame=null;cover=null;}shutting.stopLoading();shutting.setWebChromeClient(null);shutting.setWebViewClient(new WebViewClient());shutting.destroy();
        if(guest!=null)guest.clear();
    }
    void close(){if(!closed){closed=true;if(overflow!=null)overflow.dismiss();disposeWeb();}}
    void paused(){if(web!=null)web.onPause();}
    void resumed(){if(web!=null)web.onResume();}
}

