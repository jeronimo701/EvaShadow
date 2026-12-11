package ru.nanospora.evashadow2;

import java.util.List;

/** Russian text editions from the pinned official Kiwix release metadata (.meta4). */
final class WikiCatalog {
    private static final String ROOT = "https://lb.download.kiwix.org/zim/";
    record Pack(String id, String label, String path, long bytes, String sha256, String wiki) {
        String url() { return ROOT + path; }
    }
    static final List<Pack> PACKS = List.of(
        new Pack("books","Викиучебник • русский, без картинок","wikibooks/wikibooks_ru_all_nopic_2026-10.zim",44231503L,"c309369f56566b4783f67c1e72ed5375347333ba2947af355bc1334f788ed897","ru.wikibooks.org"),
        new Pack("chemistry","Википедия • химия, без картинок","wikipedia/wikipedia_ru_chemistry_nopic_2026-10.zim",31765152L,"ee037f62817b1a106eae5117639f335bea9e33f78a8b73902e482a9b34a5d5be","ru.wikipedia.org"),
        new Pack("computer","Википедия • компьютеры, без картинок","wikipedia/wikipedia_ru_computer_nopic_2026-10.zim",125744876L,"17b8111fa7ba15da8960fc8887dc93859b52338c6cad67b31537245711d2d44a","ru.wikipedia.org"),
        new Pack("travel","Викигид • русский, без картинок","wikivoyage/wikivoyage_ru_all_nopic_2026-09.zim",116107011L,"1775d7aa5ac75e984689987343e7b57fdc8f6acc85bf24a63acd800fb3ba6ec0","ru.wikivoyage.org"),
        new Pack("quote","Викицитатник • русский, без картинок","wikiquote/wikiquote_ru_all_nopic_2026-10.zim",148555200L,"e064a69db8a8748b3f6a9d9be5d8ffdf3650f3b527dfdce3e9a78cb09e9679d9","ru.wikiquote.org"),
        new Pack("dictionary","Викисловарь • русский, без картинок","wiktionary/wiktionary_ru_all_nopic_2026-09.zim",2146353166L,"ee32465ee8f8456826331b50ba26a66ee1d733d2ad62b71086d056abaa5403ea","ru.wiktionary.org"),
        new Pack("mini","Википедия • русская, краткие статьи","wikipedia/wikipedia_ru_all_mini_2026-10.zim",5980164091L,"cd6513e5ffee00d0cbfb993ba8c851ee936ec1cdc7b87077cd715e44573ed5e1","ru.wikipedia.org")
    );
}
