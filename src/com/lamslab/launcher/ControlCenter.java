package com.lamslab.launcher;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * Trung tâm điều khiển nhanh trên màn hình ô tô:
 * - Bật/tắt nhanh Wi-Fi, Bluetooth, Mạng di động (4G/5G), Điểm phát sóng (Hotspot)
 * - Thanh trượt Âm lượng Nhạc, Âm lượng Giọng nói/Thông báo, Độ sáng màn hình (nút lớn an toàn khi lái)
 * - Danh sách thông báo gần nhất từ {@link MediaListener#recentNotifs} (chạm mở, chạm ✕ xoá)
 *
 * Hoạt động tốt trên Android 8–15 kể cả máy chưa root (như Carlinkit Tbox Ultra 2),
 * tự chuyển sang Settings Panel (API 29+) hoặc trang cài đặt hệ thống khi Android chặn bật/tắt trực tiếp.
 */
final class ControlCenter {

    interface Host {
        void openEq();
        void openNotificationAccess();
        void toggleDayNight();
        void openThemeGallery();
        void openFocusMode();
        void openSavedPlaces();
        void openQuickAudio();
        void onDismiss();
    }

    private final Activity act;
    private final Palette pal;
    private final int cardRadius;
    private final int designW, designH;
    private final boolean portrait;
    private final Host host;
    private final FrameLayout overlay;
    private LinearLayout notifContainer;
    private TextView wifiSub, btSub, cellSub, hotSub;
    private View wifiTile, btTile, cellTile, hotTile;
    private final Runnable notifListener = new Runnable() {
        public void run() { refreshNotifications(); }
    };

    ControlCenter(Activity act, Palette pal, int cardRadius, int designW, int designH, boolean portrait, Host host) {
        this.act = act;
        this.pal = pal;
        this.cardRadius = cardRadius;
        this.designW = designW;
        this.designH = designH;
        this.portrait = portrait;
        this.host = host;
        this.overlay = buildView();
    }

    View getView() { return overlay; }

    void attach() {
        MediaListener.onNotifsChange = notifListener;
        refreshStates();
        refreshNotifications();
    }

    void detach() {
        if (MediaListener.onNotifsChange == notifListener) MediaListener.onNotifsChange = null;
    }

    private FrameLayout buildView() {
        FrameLayout scrim = new FrameLayout(act);
        scrim.setBackgroundColor(pal.day ? 0x8C0F1722 : 0xB3000000);
        scrim.setClickable(true);
        scrim.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dismiss(); }
        });

        LinearLayout panel = new LinearLayout(act);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(28, 24, 28, 24);
        panel.setBackground(pill(pal.day ? 0xFAF4F7FB : 0xFA141923, cardRadius + 4, pal.border));
        panel.setElevation(18);
        panel.setClickable(true);

        // Header
        LinearLayout hdr = new LinearLayout(act);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label("Trung tâm điều khiển", portrait ? 30 : 28, pal.text, true);
        hdr.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView themeBtn = chipBtn(pal.day ? "☀ Ngày → Đêm" : "🌙 Đêm → Ngày", pal.btn, pal.text);
        themeBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dismiss();
                if (host != null) host.toggleDayNight();
            }
        });
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, 54);
        tlp.rightMargin = 12;
        hdr.addView(themeBtn, tlp);

        TextView eqBtn = chipBtn("EQ", pal.btn, pal.accent);
        eqBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dismiss();
                if (host != null) host.openEq();
            }
        });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, 54);
        elp.rightMargin = 12;
        hdr.addView(eqBtn, elp);

        TextView close = label("✕", 26, pal.text, true);
        close.setGravity(Gravity.CENTER);
        close.setBackground(ripple(pal.btn, 27, 0));
        close.setContentDescription("Đóng Trung tâm điều khiển");
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dismiss(); }
        });
        hdr.addView(close, new LinearLayout.LayoutParams(54, 54));
        panel.addView(hdr, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Quick Driver Action Row: Tập trung đêm · Kho Theme · Địa điểm · Phát nhanh
        LinearLayout quickBar = new LinearLayout(act);
        quickBar.setOrientation(LinearLayout.HORIZONTAL);
        TextView focusBtn = chipBtn("🌙 Tập trung", pal.btn, pal.text);
        focusBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dismiss(); if (host != null) host.openFocusMode(); }
        });
        LinearLayout.LayoutParams ql1 = new LinearLayout.LayoutParams(0, 56, 1f);
        ql1.rightMargin = 8;
        quickBar.addView(focusBtn, ql1);

        TextView galleryBtn = chipBtn("🎨 Theme", pal.btn, pal.accent);
        galleryBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dismiss(); if (host != null) host.openThemeGallery(); }
        });
        LinearLayout.LayoutParams qlT = new LinearLayout.LayoutParams(0, 56, 1f);
        qlT.rightMargin = 8;
        quickBar.addView(galleryBtn, qlT);

        TextView placeBtn = chipBtn("📍 Địa điểm", pal.btn, pal.text);
        placeBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dismiss(); if (host != null) host.openSavedPlaces(); }
        });
        LinearLayout.LayoutParams ql2 = new LinearLayout.LayoutParams(0, 56, 1f);
        ql2.rightMargin = 8;
        quickBar.addView(placeBtn, ql2);

        TextView audioBtn = chipBtn("🔊 Phát nhanh", pal.btn, pal.text);
        audioBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dismiss(); if (host != null) host.openQuickAudio(); }
        });
        quickBar.addView(audioBtn, new LinearLayout.LayoutParams(0, 56, 1f));

        LinearLayout.LayoutParams qblp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qblp.topMargin = 14;
        panel.addView(quickBar, qblp);

        // Main body: stacked vertically on portrait screens, 2 columns on landscape screens
        LinearLayout body = new LinearLayout(act);
        body.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = 16;
        panel.addView(body, blp);

        // Quick Toggles + Sliders block
        LinearLayout left = new LinearLayout(act);
        left.setOrientation(LinearLayout.VERTICAL);
        if (portrait) {
            body.addView(left, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f);
            llp.rightMargin = 24;
            body.addView(left, llp);
        }

        int tileH = portrait ? 104 : 92;
        // Row 1 toggles: Wi-Fi & Bluetooth
        LinearLayout row1 = new LinearLayout(act);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        wifiSub = label("Đang kiểm tra…", portrait ? 17 : 15, pal.muted, false);
        wifiTile = toggleTile("Wi-Fi", wifiSub, new Runnable() {
            public void run() { onWifiClick(); }
        }, new Runnable() {
            public void run() { openSettings(Settings.ACTION_WIFI_SETTINGS); }
        });
        btSub = label("Đang kiểm tra…", portrait ? 17 : 15, pal.muted, false);
        btTile = toggleTile("Bluetooth", btSub, new Runnable() {
            public void run() { onBluetoothClick(); }
        }, new Runnable() {
            public void run() { openSettings(Settings.ACTION_BLUETOOTH_SETTINGS); }
        });
        LinearLayout.LayoutParams tileL = new LinearLayout.LayoutParams(0, tileH, 1f);
        tileL.rightMargin = 12;
        row1.addView(wifiTile, tileL);
        row1.addView(btTile, new LinearLayout.LayoutParams(0, tileH, 1f));
        left.addView(row1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Row 2 toggles: 4G/Mobile Data & Hotspot
        LinearLayout row2 = new LinearLayout(act);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        cellSub = label("Mạng di động", portrait ? 17 : 15, pal.muted, false);
        cellTile = toggleTile("Mạng 4G / 5G", cellSub, new Runnable() {
            public void run() { onMobileDataClick(); }
        }, new Runnable() {
            public void run() { openSettings(Settings.ACTION_DATA_ROAMING_SETTINGS); }
        });
        hotSub = label("Chia sẻ mạng", portrait ? 17 : 15, pal.muted, false);
        hotTile = toggleTile("Điểm phát sóng", hotSub, new Runnable() {
            public void run() { onHotspotClick(); }
        }, new Runnable() {
            public void run() { openSettings(Settings.ACTION_WIRELESS_SETTINGS); }
        });
        LinearLayout.LayoutParams r2lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2lp.topMargin = 12;
        LinearLayout.LayoutParams tileL2 = new LinearLayout.LayoutParams(0, tileH, 1f);
        tileL2.rightMargin = 12;
        row2.addView(cellTile, tileL2);
        row2.addView(hotTile, new LinearLayout.LayoutParams(0, tileH, 1f));
        left.addView(row2, r2lp);

        // Sliders card
        LinearLayout sliders = new LinearLayout(act);
        sliders.setOrientation(LinearLayout.VERTICAL);
        sliders.setPadding(20, 16, 20, 16);
        sliders.setBackground(pill(pal.btn, cardRadius, pal.border));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = 16;
        left.addView(sliders, slp);

        addVolumeSlider(sliders, "Âm lượng Nhạc", AudioManager.STREAM_MUSIC, false);
        addVolumeSlider(sliders, "Âm lượng Giọng nói / Thông báo", AudioManager.STREAM_NOTIFICATION, true);
        addBrightnessSlider(sliders);

        // Recent Notifications block
        LinearLayout right = new LinearLayout(act);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(20, 16, 20, 16);
        right.setBackground(pill(pal.btn, cardRadius, pal.border));
        if (portrait) {
            int nhBox = Math.max(220, Math.min(340, designH - 760));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, nhBox);
            rlp.topMargin = 16;
            body.addView(right, rlp);
        } else {
            body.addView(right, new LinearLayout.LayoutParams(0, 444, 0.85f));
        }

        LinearLayout nh = new LinearLayout(act);
        nh.setOrientation(LinearLayout.HORIZONTAL);
        nh.setGravity(Gravity.CENTER_VERTICAL);
        nh.addView(label("Thông báo mới nhất", portrait ? 22 : 20, pal.text, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView clearAll = label("Xoá hết", portrait ? 17 : 15, pal.accent, true);
        clearAll.setPadding(12, 8, 12, 8);
        clearAll.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                List<MediaListener.NotifItem> copy = new java.util.ArrayList<MediaListener.NotifItem>(MediaListener.recentNotifs);
                for (MediaListener.NotifItem it : copy) MediaListener.dismissNotif(it.key);
                refreshNotifications();
            }
        });
        nh.addView(clearAll);
        right.addView(nh, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(act);
        scroll.setVerticalScrollBarEnabled(false);
        notifContainer = new LinearLayout(act);
        notifContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(notifContainer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams sclp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        sclp.topMargin = 12;
        right.addView(scroll, sclp);

        int panelW = portrait ? Math.min(designW - 48, 980) : Math.min(designW - 80, 1180);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(panelW, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        scrim.addView(panel, plp);
        return scrim;
    }

    private LinearLayout toggleTile(String titleText, TextView subTv, final Runnable onClick, final Runnable onLongClick) {
        LinearLayout tile = new LinearLayout(act);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(20, 12, 20, 12);
        tile.setBackground(ripple(pal.btn, cardRadius, pal.border));
        TextView t = label(titleText, 20, pal.text, true);
        t.setSingleLine(true);
        tile.addView(t);
        subTv.setSingleLine(true);
        subTv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = 4;
        tile.addView(subTv, slp);
        tile.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { onClick.run(); }
        });
        tile.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) { onLongClick.run(); return true; }
        });
        return tile;
    }

    private void styleTile(View tile, TextView subTv, boolean active) {
        if (tile == null) return;
        tile.setBackground(ripple(active ? pal.accent : pal.btn, cardRadius, active ? 0 : pal.border));
        if (tile instanceof LinearLayout && ((LinearLayout) tile).getChildCount() > 0) {
            View c0 = ((LinearLayout) tile).getChildAt(0);
            if (c0 instanceof TextView) ((TextView) c0).setTextColor(active ? pal.onAccent : pal.text);
        }
        if (subTv != null) subTv.setTextColor(active ? (pal.onAccent & 0x00FFFFFF) | 0xD9000000 : pal.muted);
    }

    private void addVolumeSlider(LinearLayout parent, String title, final int stream, boolean topGap) {
        final AudioManager am = (AudioManager) act.getSystemService(Context.AUDIO_SERVICE);
        final int max = am != null ? Math.max(1, am.getStreamMaxVolume(stream)) : 15;
        int cur = am != null ? am.getStreamVolume(stream) : max / 2;

        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (topGap) rlp.topMargin = 14;
        parent.addView(row, rlp);

        LinearLayout hdr = new LinearLayout(act);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.addView(label(title, 16, pal.text, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView pct = label(Math.round(cur * 100f / max) + "%", 16, pal.accent, true);
        hdr.addView(pct);
        row.addView(hdr);

        SeekBar sb = new SeekBar(act);
        sb.setMax(max);
        sb.setProgress(cur);
        sb.setPadding(8, 12, 8, 4);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                pct.setText(Math.round(progress * 100f / max) + "%");
                if (fromUser && am != null) {
                    try { am.setStreamVolume(stream, progress, 0); } catch (Throwable ignored) { }
                }
            }
            public void onStartTrackingTouch(SeekBar seekBar) { }
            public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        row.addView(sb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 48));
    }

    private void addBrightnessSlider(LinearLayout parent) {
        int cur = 180;
        try { cur = Settings.System.getInt(act.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 180); }
        catch (Throwable ignored) { }
        cur = Math.max(15, Math.min(255, cur));

        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = 14;
        parent.addView(row, rlp);

        LinearLayout hdr = new LinearLayout(act);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.addView(label("Độ sáng màn hình", 16, pal.text, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView pct = label(Math.round(cur * 100f / 255f) + "%", 16, pal.accent, true);
        hdr.addView(pct);
        row.addView(hdr);

        SeekBar sb = new SeekBar(act);
        sb.setMax(240);
        sb.setProgress(cur - 15);
        sb.setPadding(8, 12, 8, 4);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int val = progress + 15;
                pct.setText(Math.round(val * 100f / 255f) + "%");
                if (!fromUser) return;
                applyBrightness(val);
            }
            public void onStartTrackingTouch(SeekBar seekBar) { }
            public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        row.addView(sb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 48));
    }

    private void applyBrightness(int val255) {
        try {
            if (Build.VERSION.SDK_INT < 23 || Settings.System.canWrite(act)) {
                Settings.System.putInt(act.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                Settings.System.putInt(act.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, val255);
            }
        } catch (Throwable ignored) { }
        try {
            WindowManager.LayoutParams lp = act.getWindow().getAttributes();
            lp.screenBrightness = Math.max(0.05f, val255 / 255f);
            act.getWindow().setAttributes(lp);
        } catch (Throwable ignored) { }
    }

    private void refreshStates() {
        // Wi-Fi
        boolean wifiOn = false;
        String ssid = "";
        try {
            WifiManager wm = (WifiManager) act.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                wifiOn = wm.isWifiEnabled();
                if (wifiOn) {
                    WifiInfo wi = wm.getConnectionInfo();
                    if (wi != null && wi.getSSID() != null) {
                        String s = wi.getSSID().replace("\"", "");
                        if (!"<unknown ssid>".equals(s) && s.length() > 0) ssid = s;
                    }
                }
            }
        } catch (Throwable ignored) { }
        wifiSub.setText(wifiOn ? (ssid.length() > 0 ? ssid : "Đang bật") : "Đang tắt · chạm để bật");
        styleTile(wifiTile, wifiSub, wifiOn);

        // Bluetooth
        boolean btOn = false;
        try {
            BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
            if (ad != null) btOn = ad.isEnabled();
        } catch (Throwable ignored) { }
        btSub.setText(btOn ? "Đang bật · giữ để mở cài đặt" : "Đang tắt · chạm để bật");
        styleTile(btTile, btSub, btOn);

        // Mobile data
        boolean cellOn = false;
        try {
            ConnectivityManager cm = (ConnectivityManager) act.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null && Build.VERSION.SDK_INT >= 23) {
                Network n = cm.getActiveNetwork();
                NetworkCapabilities nc = n != null ? cm.getNetworkCapabilities(n) : null;
                cellOn = nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
            }
        } catch (Throwable ignored) { }
        cellSub.setText(cellOn ? "Đang kết nối" : "Chạm để mở cài đặt mạng");
        styleTile(cellTile, cellSub, cellOn);

        // Hotspot (best-effort reflection for AP state on Android boxes)
        boolean hotOn = false;
        try {
            WifiManager wm = (WifiManager) act.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                Object r = wm.getClass().getMethod("isWifiApEnabled").invoke(wm);
                hotOn = Boolean.TRUE.equals(r);
            }
        } catch (Throwable ignored) { }
        hotSub.setText(hotOn ? "Đang phát Wi-Fi" : "Chạm để mở điểm phát sóng");
        styleTile(hotTile, hotSub, hotOn);
    }

    private void onWifiClick() {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                act.startActivity(new Intent("android.settings.panel.action.WIFI"));
                return;
            } catch (Throwable ignored) { }
            openSettings(Settings.ACTION_WIFI_SETTINGS);
            return;
        }
        try {
            WifiManager wm = (WifiManager) act.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                wm.setWifiEnabled(!wm.isWifiEnabled());
                overlay.postDelayed(new Runnable() { public void run() { refreshStates(); } }, 500);
                return;
            }
        } catch (Throwable ignored) { }
        openSettings(Settings.ACTION_WIFI_SETTINGS);
    }

    private void onBluetoothClick() {
        if (Build.VERSION.SDK_INT >= 33) {
            openSettings(Settings.ACTION_BLUETOOTH_SETTINGS);
            return;
        }
        try {
            BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
            if (ad != null) {
                if (ad.isEnabled()) ad.disable(); else ad.enable();
                overlay.postDelayed(new Runnable() { public void run() { refreshStates(); } }, 600);
                return;
            }
        } catch (Throwable ignored) { }
        openSettings(Settings.ACTION_BLUETOOTH_SETTINGS);
    }

    private void onMobileDataClick() {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                act.startActivity(new Intent("android.settings.panel.action.INTERNET_CONNECTIVITY"));
                return;
            } catch (Throwable ignored) { }
        }
        openSettings(Settings.ACTION_DATA_ROAMING_SETTINGS);
    }

    private void onHotspotClick() {
        try {
            Intent it = new Intent();
            it.setClassName("com.android.settings", "com.android.settings.TetherSettings");
            act.startActivity(it);
            return;
        } catch (Throwable ignored) { }
        openSettings(Settings.ACTION_WIRELESS_SETTINGS);
    }

    private void openSettings(String action) {
        try { act.startActivity(new Intent(action)); }
        catch (Throwable t) { Toast.makeText(act, "Không mở được mục cài đặt này trên thiết bị", Toast.LENGTH_SHORT).show(); }
    }

    private void refreshNotifications() {
        if (notifContainer == null) return;
        notifContainer.removeAllViews();
        if (!MediaListener.isConnected()) {
            TextView hint = label("Chưa bật quyền Truy cập thông báo.\nChạm vào đây để bật và xem thông báo ngay trên màn lái.", 16, pal.muted, false);
            hint.setPadding(16, 20, 16, 20);
            hint.setBackground(ripple(pal.card, cardRadius, pal.border));
            hint.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    dismiss();
                    if (host != null) host.openNotificationAccess();
                }
            });
            notifContainer.addView(hint, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return;
        }
        List<MediaListener.NotifItem> list = MediaListener.recentNotifs;
        if (list.isEmpty()) {
            TextView empty = label("Không có thông báo mới", 16, pal.muted, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(12, 48, 12, 48);
            notifContainer.addView(empty, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            final MediaListener.NotifItem it = list.get(i);
            LinearLayout card = new LinearLayout(act);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(14, 12, 10, 12);
            card.setBackground(ripple(pal.card, Math.max(6, cardRadius - 2), pal.border));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) clp.topMargin = 10;

            LinearLayout txt = new LinearLayout(act);
            txt.setOrientation(LinearLayout.VERTICAL);
            TextView app = label(it.appName, 13, pal.accent, true);
            app.setSingleLine(true);
            txt.addView(app);
            if (it.title.length() > 0) {
                TextView t = label(it.title, 16, pal.text, true);
                t.setSingleLine(true);
                t.setEllipsize(TextUtils.TruncateAt.END);
                txt.addView(t);
            }
            if (it.text.length() > 0) {
                TextView d = label(it.text, 14, pal.muted, false);
                d.setMaxLines(2);
                d.setEllipsize(TextUtils.TruncateAt.END);
                txt.addView(d);
            }
            card.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView del = label("✕", 16, pal.muted, true);
            del.setGravity(Gravity.CENTER);
            del.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { MediaListener.dismissNotif(it.key); }
            });
            card.addView(del, new LinearLayout.LayoutParams(44, 44));

            card.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (it.open != null) {
                        try { it.open.send(); dismiss(); } catch (Throwable ignored) { }
                    }
                }
            });
            notifContainer.addView(card, clp);
        }
    }

    private void dismiss() {
        detach();
        if (host != null) host.onDismiss();
    }

    private TextView label(String text, float sp, int color, boolean bold) {
        TextView t = new TextView(act);
        t.setText(text);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return t;
    }

    private TextView chipBtn(String text, int bg, int fg) {
        TextView t = label(text, 16, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(18, 0, 18, 0);
        t.setBackground(ripple(bg, 26, pal.border));
        return t;
    }

    private GradientDrawable pill(int color, int r, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(r);
        if (stroke != 0) g.setStroke(1, stroke);
        return g;
    }

    private RippleDrawable ripple(int color, int r, int stroke) {
        return new RippleDrawable(ColorStateList.valueOf(pal.day ? 0x22000000 : 0x33FFFFFF), pill(color, r, stroke), null);
    }
}
