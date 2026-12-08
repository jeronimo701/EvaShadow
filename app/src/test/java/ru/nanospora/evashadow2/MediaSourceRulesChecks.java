package ru.nanospora.evashadow2;
final class MediaSourceRulesChecks {
    private static int count;
    static void same(boolean expected,boolean actual){if(actual!=expected)throw new AssertionError("assertion "+count);count++;}
    static void bad(String path){
        try{MediaSourceRules.canonicalPath(path);throw new AssertionError("accepted "+path);}
        catch(IllegalArgumentException expected){count++;}
    }
    public static void main(String[] args){
        var music=new MediaSourceRules.Folder(MediaSourceRules.Kind.AUDIO,"external_primary","Music");
        same(true,music.accepts(MediaSourceRules.Kind.AUDIO,"external_primary","Music/"));
        same(true,music.accepts(MediaSourceRules.Kind.AUDIO,"external_primary","Music"));
        same(false,music.accepts(MediaSourceRules.Kind.AUDIO,"external_primary","Music-old/"));
        same(false,music.accepts(MediaSourceRules.Kind.AUDIO,"external_primary","Music/Recordings/"));
        same(false,music.accepts(MediaSourceRules.Kind.PHOTO,"external_primary","Music/"));
        same(false,music.accepts(MediaSourceRules.Kind.AUDIO,"secondary_1","Music/"));
        same(false,music.accepts(MediaSourceRules.Kind.AUDIO,"external_primary","music/"));
        same(false,music.accepts(MediaSourceRules.Kind.AUDIO,"external_primary","Music/../Music/"));
        var photos=new MediaSourceRules.Folder(MediaSourceRules.Kind.PHOTO,"external_primary","DCIM/Camera");
        same(true,photos.accepts(MediaSourceRules.Kind.PHOTO,"external_primary","DCIM/Camera/"));
        same(false,photos.accepts(MediaSourceRules.Kind.PHOTO,"external_primary","DCIM/Icons/"));
        same(false,photos.accepts(MediaSourceRules.Kind.PHOTO,"external_primary","DCIM/Camera/Icons/"));
        same(true,MediaSourceRules.matches("елка live","Ёлка","Live","Music"));
        same(false,MediaSourceRules.matches("елка live","Елка","Studio"));
        same(true,"application/pdf".equals(MediaSourceRules.documentType("MANUAL.PDF","application/octet-stream")));
        same(true,"text/plain".equals(MediaSourceRules.documentType("Readme.MD","application/octet-stream")));
        same(true,MediaSourceRules.documentType("bitmap.png","image/png")==null);
        bad("/Music");bad("Music//");bad("Music\\Recordings");bad("Music/../");bad("Music/./");bad("Music/\u0000");bad(null);
        System.out.println("MEDIA_SOURCE_RULES_PASS "+count);
    }
}