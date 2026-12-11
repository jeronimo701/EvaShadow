package ru.nanospora.evashadow2;

import android.net.Uri;
import org.json.JSONObject;

/** Scoped user-initiated draft only: no form submission, app bridge or page data extraction. */
final class GoogleGuestComposer {
    private GoogleGuestComposer(){}
    static boolean allowed(Uri url){
        return OnlineSearchPanel.allowed(OnlineSearchRoute.Provider.GOOGLE_AI,url)
            && ("www.google.com".equals(url.getHost())||"google.com".equals(url.getHost()));
    }
    static String script(String text){
        return JS+JSONObject.quote(text.replace("\u2028"," ").replace("\u2029"," "))+")";
    }
    private static final String JS="""
        (function(question){
          const path=location.pathname;
          const ai=/^\\/(?:ai|aimode)\\/?$/.test(path) ||
             (path==='/webhp' && new URLSearchParams(location.search).get('aep')==='11') ||
             (path==='/search' && new URLSearchParams(location.search).get('udm')==='50');
          if(window!==window.top || !ai ||
             !['https://www.google.com','https://google.com'].includes(location.origin)) return 'skip';
          const marker=Symbol.for('evashadow.google.aiChromeCleanup');
          let session=window[marker];
          if(!session){
            session={hidden:new Map(),observing:false};
            Object.defineProperty(window,marker,{value:session});
          }
          const restore=()=>{
            for(const [e,style] of session.hidden){
              if(style[0])e.style.setProperty('display',style[0],style[1]);
              else e.style.removeProperty('display');
            }
            session.hidden.clear();
          };
          if(document.querySelector('form#captcha-form, iframe[src*="recaptcha"], iframe[src*="captcha"], input[type="password"]')){
             restore();return 'skip';
          }
          const touchKey=Symbol.for('evashadow.google.guestDraftIntent');
          let touched=window[touchKey];
          if(!touched){
            touched=new WeakSet();
            Object.defineProperty(window,touchKey,{value:touched,configurable:false});
            const remember=event=>{
              if(!event.isTrusted || !(event.target instanceof Element))return;
              const editor=event.target.closest('textarea,[role=textbox][contenteditable]');
              if(editor)touched.add(editor);
            };
            for(const type of ['pointerdown','beforeinput','keydown','compositionstart'])
              window.addEventListener(type,remember,{capture:true,passive:true});
          }
          const labels=new Set(['задайте вопрос','задай вопрос','ask a question','ask anything']);
          const norm=s=>(s||'').trim().toLowerCase().replace(/[…:]+$/,'').replace(/\\.{3}$/,'').trim();
          const fields=Array.from(document.querySelectorAll(
            'textarea[placeholder],textarea[aria-label],[role=textbox][contenteditable=true],[role=textbox][contenteditable=plaintext-only]'
          )).filter(e=>{
            const r=e.getBoundingClientRect();
            const style=getComputedStyle(e);
            return r.width>0 && r.height>0 && style.visibility==='visible' && !e.disabled && !e.readOnly
              && !e.closest('[hidden],[inert],[aria-hidden=true]') &&
              ['placeholder','aria-label','data-placeholder','aria-placeholder'].some(a=>labels.has(norm(e.getAttribute(a))));
          });
          const chrome=new Set(['режим ии','все','картинки','видео','новости','карты','покупки','товары','книги','авиа','авиабилеты','авиарейсы',
            'ai mode','all','images','videos','news','maps','shopping','books','flights']);
          const navigation='nav,[role=navigation],[role=tablist],#hdtb,#hdtb-sc,#top_nav';
          const header='header,[role=banner],#appbar';
          const history=new Set(['история','история поиска','история ии-режима','history','search history','ai mode history']);
          const selector='a[href],button,[role=button],[role=link],[role=tab],[role=menuitem],input,textarea,select,iframe,[contenteditable=true]';
          const visible=e=>{
            const r=e.getBoundingClientRect(), c=getComputedStyle(e);
            return r.width>1&&r.height>1&&c.visibility==='visible'&&c.display!=='none'&&c.opacity!=='0';
          };
          const visibleWords=scope=>{
            const walker=document.createTreeWalker(scope,NodeFilter.SHOW_TEXT);
            for(let n=walker.nextNode();n;n=walker.nextNode()){
              if(!n.textContent.trim()||!n.parentElement||!visible(n.parentElement))continue;
              const range=document.createRange();range.selectNodeContents(n);
              const box=range.getBoundingClientRect();
              if(box.width>1&&box.height>1)return true;
            }
            return false;
          };
          const protectedView=()=>document.querySelector('form#captcha-form, iframe[src*="recaptcha"], iframe[src*="captcha"], input[type="password"]');
          const labelsOf=e=>[e.getAttribute('aria-label'),e.getAttribute('title'),e.textContent].map(norm);
          const hide=e=>{
            if(!session.hidden.has(e))session.hidden.set(e,[e.style.getPropertyValue('display'),e.style.getPropertyPriority('display')]);
            if(e.style.getPropertyValue('display')!=='none'||e.style.getPropertyPriority('display')!=='important')
              e.style.setProperty('display','none','important');
          };
          const apply=()=>{
            if(protectedView()||location.origin!=='https://www.google.com'&&location.origin!=='https://google.com'){restore();return;}
            const p=location.pathname;
            const qs=new URLSearchParams(location.search);
            if(!(/^\\/(?:ai|aimode)\\/?$/.test(p)||p==='/webhp'&&qs.get('aep')==='11'||p==='/search'&&qs.get('udm')==='50')){restore();return;}
            for(const e of session.hidden.keys())if(!e.isConnected)session.hidden.delete(e);
            for(const a of document.querySelectorAll('a[href^="https://accounts.google.com/"]')){
              if(labelsOf(a).some(x=>['войти','sign in'].includes(x)))hide(a);
            }

            // Google AI mobile masthead verified against the signed-out live page.
            // If Google changes this shape, leave it alone rather than hide arbitrary controls.
            for(const mast of document.querySelectorAll('header.Bvfzle[jsname=NWrsyb]')){
              const logo=mast.querySelector('div.qlUVRe > a.DAExNc:has(> svg)');
              const threads=mast.querySelector('div.KCMqmc > a.ilLN6b.FyY3Xc[role=button]:has(svg.wrfzEb)');
              if(!logo||!threads||mast.querySelector('form,input,textarea,select,iframe,[contenteditable=true]'))continue;
              hide(logo);hide(threads);
              if(!visibleWords(mast)&&![...mast.querySelectorAll(selector)].some(visible)){
                let wrap=mast;
                // These exact single-child wrappers were observed in both native guest views.
                for(const path of ['div.CGrfRb','div.Xx7Mif.E5eFb[jsname=P9ya7d]','span.LoygGf[jsname=uXPIde]']){
                  const parent=wrap.parentElement;
                  if(!parent?.matches(path)||parent.children.length!==1||
                      parent.querySelector('form,input,textarea,select,iframe,[contenteditable=true]'))break;
                  wrap=parent;
                }
                hide(wrap);
              }
            }

            // This is the verified mobile category strip, never a generic role=list.
            // Require the AI-mode tab and every linked peer to have the Google tab shape.
            const extraTabs=new Set(['ещё','еще','веб','форумы','финансы','короткие видео','инструменты','more','web','forums','finance','short videos','tools']);
            if(p==='/search'&&qs.get('udm')==='50')
            for(const list of document.querySelectorAll('div.YkNJDb[role=list]')){
              const items=[...list.children];
              const links=[...list.querySelectorAll('a.XVMlrc[role=link]')].filter(link=>
                link.closest('div[role=listitem][jsname=xBNgKe]')?.parentElement===list);
              if(!links.some(a=>labelsOf(a).some(x=>x==='режим ии'||x==='ai mode')))continue;
              for(const link of links){
                if(labelsOf(link).some(x=>chrome.has(x)||extraTabs.has(x))&&!link.querySelector('input,textarea,select,[contenteditable=true]'))hide(link);
              }
              if(items.length>25||visibleWords(list)||[...list.querySelectorAll(selector)].some(visible))continue;
              // Collapse only shallow tab decoration, not a parent that includes the answer or other UI.
              let strip=list;
              for(let i=0;i<2;i++){
                const around=strip.parentElement;
                if(!around||around.tagName!=='DIV'||around.matches('article,section,[role=main],[role=banner]')||
                    around.getBoundingClientRect().height>84||around.querySelector('form,input,textarea,select,iframe,[contenteditable=true]')||
                    visibleWords(around)||[...around.querySelectorAll(selector)].some(e=>!list.contains(e)&&visible(e)))break;
                strip=around;
              }
              hide(strip);
            }

            // Semantic fallback for known older layouts. Individual categories only;
            // this cannot remove a reply, source links, or the user's input.
            for(const region of document.querySelectorAll(navigation)){
              const controls=Array.from(region.querySelectorAll('a[href],button,[role=tab]'));
              const tabs=controls.filter(a=>labelsOf(a).some(x=>chrome.has(x)));
              if(tabs.length<2 && !region.matches('[role=tablist]'))continue;
              for(const a of tabs){
                if(a.querySelector('input,textarea,[contenteditable=true]'))continue;
                hide(a);
              }
            }
            for(const region of document.querySelectorAll(header)){
              for(const a of region.querySelectorAll('a[href],button,[role=button]')){
                if(a.querySelector('input,textarea,[contenteditable=true]'))continue;
                const labels=labelsOf(a);
                if(labels.some(x=>history.has(x)))hide(a);
                if(a.tagName!=='A')continue;
                const href=new URL(a.href,location.href);
                const logo=a.querySelector('img[alt="Google"],svg[aria-label="Google"]');
                if(href.origin===location.origin && ['/','/webhp'].includes(href.pathname) &&
                    (logo||labels.includes('google')))hide(a);
              }
            }
          };
          apply();
          if(!session.observing&&document.body){
            session.observing=true;
            let pending=false;
            const observer=new MutationObserver(()=>{
              if(pending)return;
              pending=true;
              requestAnimationFrame(()=>{pending=false;apply();});
            });
            observer.observe(document.body,{childList:true,subtree:true,attributes:true,attributeFilter:['style','class','role','aria-label','hidden']});
            setTimeout(()=>observer.disconnect(),20000);
          }
          if(fields.length!==1)return 'missing';
          const e=fields[0];
          if(!question || touched.has(e) || (e.value||e.textContent||'').trim())return 'retained';
          if(e instanceof HTMLTextAreaElement){
            const setter=Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype,'value').set;
            setter.call(e,question);
          }else if(e.isContentEditable){
            e.textContent=question;
          }else return 'skip';
          e.dispatchEvent(new InputEvent('input',{bubbles:true,composed:true,inputType:'insertText',data:question}));
          return 'filled';
        })(
        """;
}