package ru.nanospora.evashadow2;

import android.content.Context;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.WeakHashMap;

/** Bundled, offline in-app typography. Changing faces keeps editors and drafts intact. */
final class AppTypography {
    private static final String PREFS="shadow_app_appearance", KEY="appTypeface";

    enum Option {
        UBUNTU("ubuntu","Ubuntu","Шрифт по умолчанию"),
        SYSTEM("system","Системный","Шрифт Android"),
        MANROPE("manrope","Manrope","Геометричный, с открытыми буквами"),
        IBM_PLEX_SANS("ibm_plex_sans","IBM Plex Sans","Строгий, с чёткими деталями"),
        PT_SANS("pt_sans","PT Sans","Привычные формы русских букв"),
        GOLOS_TEXT("golos_text","Golos Text","Спокойный шрифт для длинных сообщений"),
        ONEST("onest","Onest","Мягкие формы, чистый рисунок"),
        CAVEAT("caveat","Caveat","Разборчивый рукописный шрифт");

        final String id, label, description;
        final Typeface[] styles=new Typeface[4];
        Typeface medium;
        Option(String id,String label,String description){
            this.id=id;this.label=label;this.description=description;
        }

        Typeface styled(Context c,int style){
            if(styles[style]==null){
                boolean italic=(style&Typeface.ITALIC)!=0;
                boolean bold=(style&Typeface.BOLD)!=0;
                if(this==UBUNTU)styles[style]=Typeface.create(c.getResources().getFont(R.font.ubuntu_family),style);
                else if(this==SYSTEM)styles[style]=Typeface.defaultFromStyle(style);
                else if(this==PT_SANS){
                    String suffix=bold?(italic?"_bold_italic":"_bold"):(italic?"_italic":"");
                    styles[style]=asset(c,id+suffix,0);
                }else{
                    String suffix=this==IBM_PLEX_SANS&&italic?"_italic":"";
                    Typeface face=asset(c,id+suffix,bold?700:400);
                    styles[style]=Typeface.create(face,bold?700:400,italic);
                }
            }
            return styles[style];
        }

        Typeface medium(Context c){
            if(medium==null){
                medium=switch(this){
                    case UBUNTU -> c.getResources().getFont(R.font.ubuntu_medium);
                    case SYSTEM -> Typeface.create("sans-serif-medium",Typeface.NORMAL);
                    case PT_SANS -> styled(c,Typeface.NORMAL);
                    default -> asset(c,id,500);
                };
            }
            return medium;
        }
    }

    static Option selected(Context c){
        String id=c.getSharedPreferences(PREFS,0).getString(KEY,"ubuntu");
        for(Option option:Option.values())if(option.id.equals(id))return option;
        return Option.UBUNTU;
    }
    static void select(Context c,Option value){c.getSharedPreferences(PREFS,0).edit().putString(KEY,value.id).apply();}
    static Typeface medium(Context c){return selected(c).medium(c);}
    private static Typeface asset(Context c,String file,int weight){
        Typeface.Builder b=new Typeface.Builder(c.getAssets(),"typefaces/"+file+".ttf");
        if(weight>0)b.setFontVariationSettings("'wght' "+weight).setWeight(weight);
        Typeface loaded=b.build();
        return loaded!=null?loaded:Typeface.DEFAULT;
    }

    private record Face(Option option,Typeface original,Typeface applied){}
    private final View root;
    private final WeakHashMap<TextView,Face> originals=new WeakHashMap<>();
    AppTypography(View root){
        this.root=root;
        root.getViewTreeObserver().addOnGlobalLayoutListener(this::refresh);
        refresh();
    }
    void refresh(){visit(root,selected(root.getContext()));}
    private void visit(View view,Option option){
        if(view instanceof TextView t){
            var current=t.getTypeface();
            Face before=originals.get(t);
            if(option==Option.SYSTEM){
                originals.remove(t);
                if(before!=null&&current==before.applied())t.setTypeface(before.original());
            }else if(current!=Typeface.MONOSPACE&&(before==null||before.option()!=option||current!=before.applied())){
                Typeface original=before!=null&&current==before.applied()?before.original():current;
                Typeface applied=option.styled(root.getContext(),original==null?Typeface.NORMAL:original.getStyle()&3);
                t.setTypeface(applied);
                originals.put(t,new Face(option,original,t.getTypeface()));
            }
        }
        if(view instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)visit(g.getChildAt(i),option);
    }
}
