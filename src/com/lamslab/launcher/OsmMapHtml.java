package com.lamslab.launcher;

import java.util.Locale;

/**
 * Sinh trang HTML5 Canvas bản đồ OpenStreetMap chuẩn buồng lái (thuần nội bộ, 0 thư viện CDN, 0 API key):
 *  - Dùng tile OpenStreetMap chuẩn (miễn phí, không cần API key) + tự động dự phòng sang Google Road VN nếu OSM chậm/lỗi
 *  - Chế độ Tối thật bằng bộ lọc canvas chỉ áp lên lớp bản đồ (giữ nguyên màu mũi tên xe & nút điều khiển)
 *  - Tự xoay theo hướng xe chạy (Heading-up) khi xe di chuyển (> 5 km/h) + mũi tên định vị xe ngay tâm
 *  - Nút phóng to (+), thu nhỏ (−), xoay hướng (🧭), căn giữa (◎) gọn ở góc trên phải không bị cắt trên màn dọc
 *  - Cập nhật mượt qua JS {@code window.vcarSetPos(lat, lon, bearing, speedKmh)} không cần tải lại WebView.
 *
 * Thuần Java để chạy unit test trực tiếp không cần Android SDK.
 */
public final class OsmMapHtml {
    public static final String TILE_PRIMARY = "https://tile.openstreetmap.org/{z}/{x}/{y}.png";
    public static final String TILE_FALLBACK = "https://mt1.google.com/vt/lyrs=m&hl=vi&x={x}&y={y}&z={z}";

    private OsmMapHtml() { }

    /** Trả về URL tile chính (không cần API key). */
    public static String tileTemplate(boolean isDay) {
        return TILE_PRIMARY;
    }

    /** Sinh trang HTML hoàn chỉnh cho WebView ô Bản đồ. */
    public static String build(double initLat, double initLon, boolean isDay, int accentColor) {
        double lat = Double.isNaN(initLat) ? 21.0285 : initLat;
        double lon = Double.isNaN(initLon) ? 105.8542 : initLon;
        int initZoom = Double.isNaN(initLat) ? 6 : 16;
        String bg = isDay ? "#E8ECEF" : "#0B111A";
        String ctrlBg = isDay ? "rgba(255,255,255,0.92)" : "rgba(15,23,34,0.88)";
        String ctrlFg = isDay ? "#0F1722" : "#F2F5F8";
        String accent = String.format(Locale.US, "#%06X", accentColor & 0xFFFFFF);
        String darkFlag = isDay ? "false" : "true";

        return "<!doctype html><html><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no'>"
                + "<style>"
                + "html,body{margin:0;padding:0;width:100%;height:100%;overflow:hidden;background:" + bg + ";touch-action:none;font-family:sans-serif}"
                + "canvas{display:block;width:100%;height:100%}"
                + ".ctrls{position:fixed;right:10px;top:10px;display:flex;flex-direction:column;gap:6px;z-index:5}"
                + ".btn{width:38px;height:38px;border-radius:19px;border:0;background:" + ctrlBg + ";color:" + ctrlFg
                + ";font-size:19px;font-weight:700;box-shadow:0 2px 8px rgba(0,0,0,0.32);display:flex;align-items:center;justify-content:center;padding:0}"
                + ".btn.on{background:" + accent + ";color:#fff}"
                + ".attr{position:fixed;right:10px;bottom:4px;font-size:9px;color:" + ctrlFg + ";opacity:0.55;pointer-events:none}"
                + "</style></head><body>"
                + "<canvas id='c'></canvas>"
                + "<div class='ctrls'>"
                + "<button class='btn' id='zi' aria-label='Phóng to'>+</button>"
                + "<button class='btn' id='zo' aria-label='Thu nhỏ'>−</button>"
                + "<button class='btn on' id='hd' aria-label='Xoay theo hướng xe'>🧭</button>"
                + "<button class='btn on' id='rc' aria-label='Về vị trí xe'>◎</button>"
                + "</div>"
                + "<div class='attr'>© OpenStreetMap</div>"
                + "<script>"
                + "(function(){"
                + "var cv=document.getElementById('c'),ctx=cv.getContext('2d');"
                + "var TILE='" + TILE_PRIMARY + "',FALLBACK='" + TILE_FALLBACK + "',ACCENT='" + accent + "',BG='" + bg + "',DARK=" + darkFlag + ";"
                + "var lat=" + String.format(Locale.US, "%.6f", lat) + ",lon=" + String.format(Locale.US, "%.6f", lon) + ";"
                + "var carLat=lat,carLon=lon,bearing=0,smoothB=0,speed=0,z=" + initZoom + ";"
                + "var follow=true,headingUp=true,tiles={},cacheOrder=[],useFb=false;"
                + "function resize(){var dpr=Math.min(window.devicePixelRatio||1,2);cv.width=Math.max(1,Math.floor(window.innerWidth*dpr));cv.height=Math.max(1,Math.floor(window.innerHeight*dpr));ctx.setTransform(dpr,0,0,dpr,0,0);draw();}"
                + "function lon2x(lo,zm){return (lo+180)/360*Math.pow(2,zm);}"
                + "function lat2y(la,zm){var r=la*Math.PI/180;return (1-Math.log(Math.tan(r)+1/Math.cos(r))/Math.PI)/2*Math.pow(2,zm);}"
                + "function x2lon(x,zm){return x/Math.pow(2,zm)*360-180;}"
                + "function y2lat(y,zm){var n=Math.PI-2*Math.PI*y/Math.pow(2,zm);return 180/Math.PI*Math.atan(0.5*(Math.exp(n)-Math.exp(-n)));}"
                + "function tileUrl(tpl,zm,tx,ty){return tpl.replace('{z}',zm).replace('{x}',tx).replace('{y}',ty);}"
                + "function getTile(zm,tx,ty){"
                + "var max=1<<zm;if(ty<0||ty>=max)return null;tx=((tx%max)+max)%max;"
                + "var k=zm+'/'+tx+'/'+ty;var t=tiles[k];if(t)return t;"
                + "if(cacheOrder.length>96){var old=cacheOrder.shift();delete tiles[old];}"
                + "var im=new Image();im.ok=false;im.fb=useFb;"
                + "im.onload=function(){im.ok=true;draw();};"
                + "im.onerror=function(){if(!im.fb){im.fb=true;useFb=true;im.src=tileUrl(FALLBACK,zm,tx,ty);}};"
                + "im.src=tileUrl(useFb?FALLBACK:TILE,zm,tx,ty);"
                + "tiles[k]=im;cacheOrder.push(k);return im;}"
                + "function draw(){"
                + "var w=window.innerWidth,h=window.innerHeight;ctx.fillStyle=BG;ctx.fillRect(0,0,w,h);"
                + "var cx=lon2x(lon,z),cy=lat2y(lat,z);"
                + "var rot=headingUp?(-smoothB*Math.PI/180):0;"
                + "var diag=Math.hypot(w,h)/2+256;"
                + "var span=Math.ceil(diag/256)+1;"
                + "ctx.save();ctx.translate(w/2,h*0.46);if(rot)ctx.rotate(rot);"
                + "if(DARK&&typeof ctx.filter!=='undefined'){ctx.filter='invert(92%) hue-rotate(180deg) brightness(0.90) contrast(0.95) saturate(0.85)';}"
                + "var ix=Math.floor(cx),iy=Math.floor(cy);"
                + "for(var dx=-span;dx<=span;dx++){for(var dy=-span;dy<=span;dy++){"
                + "var im=getTile(z,ix+dx,iy+dy);if(im&&im.ok){"
                + "ctx.drawImage(im,Math.floor((ix+dx-cx)*256),Math.floor((iy+dy-cy)*256),257,257);"
                + "}}}"
                + "if(typeof ctx.filter!=='undefined'){ctx.filter='none';}"
                + "var px=(lon2x(carLon,z)-cx)*256,py=(lat2y(carLat,z)-cy)*256;"
                + "ctx.save();ctx.translate(px,py);ctx.rotate(smoothB*Math.PI/180);"
                + "ctx.beginPath();ctx.arc(0,0,20,0,Math.PI*2);ctx.fillStyle='rgba(61,169,252,0.24)';ctx.fill();"
                + "ctx.beginPath();ctx.moveTo(0,-15);ctx.lineTo(10,11);ctx.lineTo(0,5);ctx.lineTo(-10,11);ctx.closePath();"
                + "ctx.fillStyle=ACCENT;ctx.fill();ctx.lineWidth=2.5;ctx.strokeStyle='#FFFFFF';ctx.stroke();"
                + "ctx.restore();ctx.restore();}"
                + "function syncBtns(){document.getElementById('rc').className='btn'+(follow?' on':'');document.getElementById('hd').className='btn'+(headingUp?' on':'');}"
                + "document.getElementById('zi').onclick=function(){if(z<18){z++;draw();}};"
                + "document.getElementById('zo').onclick=function(){if(z>4){z--;draw();}};"
                + "document.getElementById('hd').onclick=function(){headingUp=!headingUp;syncBtns();draw();};"
                + "document.getElementById('rc').onclick=function(){follow=true;lat=carLat;lon=carLon;if(z<15)z=16;syncBtns();draw();};"
                + "var drag=null;"
                + "cv.addEventListener('pointerdown',function(e){drag={x:e.clientX,y:e.clientY};});"
                + "cv.addEventListener('pointermove',function(e){if(!drag)return;var dx=e.clientX-drag.x,dy=e.clientY-drag.y;drag={x:e.clientX,y:e.clientY};"
                + "follow=false;syncBtns();var rot=headingUp?(smoothB*Math.PI/180):0;"
                + "var rdx=dx*Math.cos(rot)-dy*Math.sin(rot),rdy=dx*Math.sin(rot)+dy*Math.cos(rot);"
                + "lon=x2lon(lon2x(lon,z)-rdx/256,z);lat=Math.max(-82,Math.min(82,y2lat(lat2y(lat,z)-rdy/256,z)));draw();});"
                + "cv.addEventListener('pointerup',function(){drag=null;});cv.addEventListener('pointercancel',function(){drag=null;});"
                + "window.vcarSetPos=function(la,lo,br,sp){"
                + "if(isNaN(la)||isNaN(lo))return;carLat=la;carLon=lo;speed=sp||0;"
                + "if(speed>=5&&!isNaN(br)){var diff=((br-smoothB+540)%360)-180;smoothB=(smoothB+diff*0.35+360)%360;bearing=br;}"
                + "if(follow){lat=carLat;lon=carLon;if(z<14)z=16;}draw();};"
                + "window.addEventListener('resize',resize);resize();syncBtns();"
                + "})();</script></body></html>";
    }

    /** Sinh lời gọi JS cập nhật vị trí/hướng xe mượt mà không tải lại WebView. */
    public static String jsUpdatePos(double lat, double lon, float bearing, float speedKmh) {
        if (Double.isNaN(lat) || Double.isNaN(lon)) return "";
        float b = Float.isNaN(bearing) ? 0f : bearing;
        float s = Float.isNaN(speedKmh) ? 0f : Math.max(0f, speedKmh);
        return String.format(Locale.US, "if(window.vcarSetPos)window.vcarSetPos(%.6f,%.6f,%.1f,%.1f);", lat, lon, b, s);
    }
}
