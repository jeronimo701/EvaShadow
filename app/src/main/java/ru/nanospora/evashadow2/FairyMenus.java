package ru.nanospora.evashadow2;

import android.app.AlertDialog;
import android.content.Context;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.widget.PopupMenu;

/** Style app-owned floating UI without affecting OS permission, settings or picker screens. */
final class FairyMenus {
    private FairyMenus() {}

    static AlertDialog.Builder alert(Context owner) {
        return new AlertDialog.Builder(owner, R.style.FairyGlassAlert);
    }

    static PopupMenu popup(Context owner, View anchor) {
        return new PopupMenu(new ContextThemeWrapper(owner, R.style.FairyGlassPopup), anchor);
    }
}
