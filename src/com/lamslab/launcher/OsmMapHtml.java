package com.lamslab.launcher;

import java.util.Locale;

/**
 * Sinh trang bản đồ 3D Vector chuẩn buồng lái (MapLibre GL JS + OpenFreeMap) với dự phòng 2D Canvas tự động:
 *  - 100% miễn phí, 0 API key, 0 watermark, không cần Root / ADB / Freeform
 *  - Bản đồ vector 3D góc nghiêng 58° ({@code pitch: 58}), tự xoay theo hướng xe (Heading-up),
 *    chữ tên đường tiếng Việt luôn đứng thẳng dù xoay 360°
 *  - Giao diện Đêm ({@code openfreemap/dark}) nền tối sâu sắc nét & Ngày ({@code openfreemap/liberty}) 3D công trình
 *  - Mũi tên định vị xe phát sáng ngay tâm bám theo tọa độ GPS mượt qua {@code window.vcarSetPos(lat, lon, bearing, speedKmh)}
 *  - Bộ nút gọn góc trên phải: Phóng to (+), Thu nhỏ (−), Đổi góc nhìn 3D/2D, Xoay hướng (🧭), Căn giữa (◎)
 *  - Tự động rơi êm về bộ vẽ 2D HTML5 Canvas (OpenStreetMap + Google Road VN) nếu mất mạng CDN hoặc máy không hỗ trợ WebGL.
 *
 * Thuần Java để chạy unit test trực tiếp không cần Android SDK.
 */
public final class OsmMapHtml {
    public static final String MAPLIBRE_JS = "https://unpkg.com/maplibre-gl@4.7.1/dist/maplibre-gl.js";
    public static final String MAPLIBRE_CSS = "https://unpkg.com/maplibre-gl@4.7.1/dist/maplibre-gl.css";
    public static final String STYLE_DARK = "https://tiles.openfreemap.org/styles/dark";
    public static final String STYLE_DAY = "https://tiles.openfreemap.org/styles/liberty";

    public static final String TILE_PRIMARY = "https://tile.openstreetmap.org/{z}/{x}/{y}.png";
    public static final String TILE_FALLBACK = "https://mt1.google.com/vt/lyrs=m&hl=vi&x={x}&y={y}&z={z}";

    private OsmMapHtml() { }

    /** Trả về URL style 3D vector OpenFreeMap theo chế độ ngày/đêm (không cần API key). */
    public static String styleUrl(boolean isDay) {
        return isDay ? STYLE_DAY : STYLE_DARK;
    }

    /** Trả về URL tile 2D dự phòng chính (không cần API key). */
    public static String tileTemplate(boolean isDay) {
        return TILE_PRIMARY;
    }

    /** Sinh trang HTML hoàn chỉnh cho WebView ô Bản đồ. */
    public static String build(double initLat, double initLon, boolean isDay, int accentColor) {
        boolean hasFix = !Double.isNaN(initLat) && !Double.isNaN(initLon);
        double lat = hasFix ? initLat : 21.0285;
        double lon = hasFix ? initLon : 105.8542;
        double initZoom = hasFix ? 16.5 : 6.0;
        int initZoomInt = hasFix ? 16 : 6;
        int initPitch = hasFix ? 58 : 0;
        String style = styleUrl(isDay);
        String bg = isDay ? "#E8ECEF" : "#0B111A";
        String ctrlBg = isDay ? "rgba(255,255,255,0.92)" : "rgba(15,23,34,0.88)";
        String ctrlFg = isDay ? "#0F1722" : "#F2F5F8";
        String accent = String.format(Locale.US, "#%06X", accentColor & 0xFFFFFF);
        String darkFlag = isDay ? "false" : "true";

        return "<!doctype html><html><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no'>"
                + "<link rel='stylesheet' href='" + MAPLIBRE_CSS + "'>"
                + "<style>"
                + "html,body{margin:0;padding:0;width:100%;height:100%;overflow:hidden;background:" + bg + ";touch-action:none;font-family:sans-serif}"
                + "#m3d,#c2d{position:fixed;inset:0;width:100%;height:100%}"
                + "#c2d{display:none}"
                + ".maplibregl-ctrl-logo,.maplibregl-ctrl-attrib{display:none!important}"
                + ".ctrls{position:fixed;right:10px;top:10px;display:flex;flex-direction:column;gap:5px;z-index:10}"
                + ".btn{width:36px;height:36px;border-radius:18px;border:1px solid rgba(255,255,255,0.14);background:" + ctrlBg + ";color:" + ctrlFg
                + ";font-size:17px;font-weight:700;box-shadow:0 2px 8px rgba(0,0,0,0.38);display:flex;align-items:center;justify-content:center;padding:0;line-height:1}"
                + ".btn.txt{font-size:12px;letter-spacing:-0.3px}"
                + ".btn.on{background:" + accent + ";color:#fff;border-color:rgba(255,255,255,0.28)}"
                + ".puck{width:42px;height:42px;position:relative;pointer-events:none}"
                + ".puck .halo{position:absolute;inset:0;border-radius:50%;background:radial-gradient(circle,rgba(61,169,252,0.42) 0%,rgba(61,169,252,0.0) 72%)}"
                + ".puck svg{position:absolute;left:5px;top:5px;width:32px;height:32px;filter:drop-shadow(0 2px 5px rgba(0,0,0,0.55))}"
                + ".attr{position:fixed;right:10px;bottom:4px;font-size:9px;color:" + ctrlFg + ";opacity:0.5;pointer-events:none;z-index:8}"
                + "</style></head><body>"
                + "<div id='m3d'></div>"
                + "<canvas id='c2d'></canvas>"
                + "<div class='ctrls'>"
                + "<button class='btn' id='zi' aria-label='Phóng to'>+</button>"
                + "<button class='btn' id='zo' aria-label='Thu nhỏ'>−</button>"
                + "<button class='btn txt on' id='v3' aria-label='Chuyển 3D/2D'>3D</button>"
                + "<button class='btn on' id='hd' aria-label='Xoay theo hướng xe'>🧭</button>"
                + "<button class='btn on' id='rc' aria-label='Về vị trí xe'>◎</button>"
                + "</div>"
                + "<div class='attr'>© OpenFreeMap · OpenStreetMap</div>"
                + "<script>"
                + "(function(){"
                + "var STYLE='" + style + "',TILE='" + TILE_PRIMARY + "',FALLBACK='" + TILE_FALLBACK + "',ACCENT='" + accent + "',BG='" + bg + "',DARK=" + darkFlag + ";"
                + "var lat=" + String.format(Locale.US, "%.6f", lat) + ",lon=" + String.format(Locale.US, "%.6f", lon) + ";"
                + "var carLat=lat,carLon=lon,bearing=0,smoothB=0,speed=0,z=" + initZoomInt + ",z3=" + String.format(Locale.US, "%.1f", initZoom) + ",initPitch=" + initPitch + ";"
                + "var follow=true,headingUp=true,view3d=true,mode='boot',map=null,marker=null,styleReady=false;"
                + "var bZi=document.getElementById('zi'),bZo=document.getElementById('zo'),bV3=document.getElementById('v3'),bHd=document.getElementById('hd'),bRc=document.getElementById('rc');"
                + "function syncBtns(){"
                + "bRc.className='btn'+(follow?' on':'');"
                + "bHd.className='btn'+(headingUp?' on':'');"
                + "bV3.className='btn txt'+(view3d?' on':'');"
                + "bV3.textContent=view3d?'3D':'2D';"
                + "bV3.style.display=(mode==='2d')?'none':'flex';"
                + "}"
                + "function applyBearing(br,sp){"
                + "if(sp>=5&&!isNaN(br)){var diff=((br-smoothB+540)%360)-180;smoothB=(smoothB+diff*0.35+360)%360;bearing=br;}"
                + "}"
                // ---- Động cơ 2D Canvas dự phòng (hoạt động không cần CDN / WebGL) ----
                + "var cv=document.getElementById('c2d'),ctx=cv.getContext('2d'),tiles={},cacheOrder=[],useFb=false,drag=null,init2d=false;"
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
                + "im.onload=function(){im.ok=true;draw2d();};"
                + "im.onerror=function(){if(!im.fb){im.fb=true;useFb=true;im.src=tileUrl(FALLBACK,zm,tx,ty);}};"
                + "im.src=tileUrl(useFb?FALLBACK:TILE,zm,tx,ty);"
                + "tiles[k]=im;cacheOrder.push(k);return im;}"
                + "function draw2d(){"
                + "if(mode!=='2d')return;"
                + "var w=window.innerWidth,h=window.innerHeight;ctx.fillStyle=BG;ctx.fillRect(0,0,w,h);"
                + "var cx=lon2x(lon,z),cy=lat2y(lat,z);"
                + "var rot=headingUp?(-smoothB*Math.PI/180):0;"
                + "var diag=Math.hypot(w,h)/2+256;var span=Math.ceil(diag/256)+1;"
                + "ctx.save();ctx.translate(w/2,h*0.50);if(rot)ctx.rotate(rot);"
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
                + "function resize2d(){if(mode!=='2d')return;var dpr=Math.min(window.devicePixelRatio||1,2);cv.width=Math.max(1,Math.floor(window.innerWidth*dpr));cv.height=Math.max(1,Math.floor(window.innerHeight*dpr));ctx.setTransform(dpr,0,0,dpr,0,0);draw2d();}"
                + "function start2d(){"
                + "if(mode==='2d')return;mode='2d';"
                + "try{if(map){map.remove();map=null;}}catch(e){}"
                + "document.getElementById('m3d').style.display='none';cv.style.display='block';"
                + "if(!init2d){init2d=true;"
                + "cv.addEventListener('pointerdown',function(e){drag={x:e.clientX,y:e.clientY};});"
                + "cv.addEventListener('pointermove',function(e){if(!drag)return;var dx=e.clientX-drag.x,dy=e.clientY-drag.y;drag={x:e.clientX,y:e.clientY};"
                + "follow=false;syncBtns();var rot=headingUp?(smoothB*Math.PI/180):0;"
                + "var rdx=dx*Math.cos(rot)-dy*Math.sin(rot),rdy=dx*Math.sin(rot)+dy*Math.cos(rot);"
                + "lon=x2lon(lon2x(lon,z)-rdx/256,z);lat=Math.max(-82,Math.min(82,y2lat(lat2y(lat,z)-rdy/256,z)));draw2d();});"
                + "cv.addEventListener('pointerup',function(){drag=null;});cv.addEventListener('pointercancel',function(){drag=null;});"
                + "window.addEventListener('resize',resize2d);}"
                + "syncBtns();resize2d();}"
                // ---- Động cơ 3D Vector MapLibre GL + OpenFreeMap ----
                + "function makePuck(){"
                + "var el=document.createElement('div');el.className='puck';"
                + "el.innerHTML=\"<div class='halo'></div><svg viewBox='0 0 36 36'><path d='M18 3 L30 30 L18 23.5 L6 30 Z' fill='\"+ACCENT+\"' stroke='#FFFFFF' stroke-width='2.6' stroke-linejoin='round'/></svg>\";"
                + "return el;}"
                + "function cam3d(dur){"
                + "if(mode!=='3d'||!map)return;"
                + "map.easeTo({center:[carLon,carLat],zoom:z3,bearing:headingUp?smoothB:0,pitch:view3d?58:0,duration:dur,easing:function(t){return t;},padding:{top:54,bottom:64,left:0,right:0}});"
                + "}"
                + "function start3d(){"
                + "if(mode==='3d'||mode==='2d')return;"
                + "if(typeof window.maplibregl==='undefined'){start2d();return;}"
                + "try{"
                + "mode='3d';"
                + "map=new maplibregl.Map({container:'m3d',style:STYLE,center:[carLon,carLat],zoom:z3,pitch:view3d?initPitch:0,bearing:0,attributionControl:false,antialias:true,maxPitch:72});"
                + "marker=new maplibregl.Marker({element:makePuck(),rotationAlignment:'map',pitchAlignment:'map'}).setLngLat([carLon,carLat]).addTo(map);"
                + "map.on('load',function(){styleReady=true;if(follow)cam3d(300);});"
                + "map.on('error',function(){if(!styleReady)start2d();});"
                + "map.on('dragstart',function(){if(follow){follow=false;syncBtns();}});"
                + "map.on('zoomend',function(){if(map&&!follow)z3=Math.max(4,Math.min(19,map.getZoom()));});"
                + "setTimeout(function(){if(mode==='3d'&&!styleReady)start2d();},7000);"
                + "syncBtns();"
                + "}catch(e){start2d();}}"
                // ---- Nút điều khiển chung cho cả 3D & 2D ----
                + "bZi.onclick=function(){"
                + "if(mode==='3d'&&map){z3=Math.min(19,map.getZoom()+1);map.easeTo({zoom:z3,duration:260});}"
                + "else if(z<18){z++;draw2d();}};"
                + "bZo.onclick=function(){"
                + "if(mode==='3d'&&map){z3=Math.max(4,map.getZoom()-1);map.easeTo({zoom:z3,duration:260});}"
                + "else if(z>4){z--;draw2d();}};"
                + "bV3.onclick=function(){"
                + "view3d=!view3d;syncBtns();"
                + "if(mode==='3d'&&map){map.easeTo({pitch:view3d?58:0,duration:380});}};"
                + "bHd.onclick=function(){"
                + "headingUp=!headingUp;syncBtns();"
                + "if(mode==='3d'&&map){map.easeTo({bearing:headingUp?smoothB:0,duration:350});}"
                + "else draw2d();};"
                + "bRc.onclick=function(){"
                + "follow=true;lat=carLat;lon=carLon;if(z<15)z=16;if(z3<15.5)z3=16.5;syncBtns();"
                + "if(mode==='3d'&&map)cam3d(450);else draw2d();};"
                + "window.vcarSetPos=function(la,lo,br,sp){"
                + "if(isNaN(la)||isNaN(lo))return;"
                + "carLat=la;carLon=lo;speed=sp||0;applyBearing(br,speed);"
                + "if(mode==='3d'&&map){"
                + "if(marker){marker.setLngLat([carLon,carLat]);marker.setRotation(smoothB);}"
                + "if(follow){if(z3<14)z3=16.5;cam3d(650);}"
                + "}else if(mode==='2d'){"
                + "if(follow){lat=carLat;lon=carLon;if(z<14)z=16;}draw2d();"
                + "}else{lat=carLat;lon=carLon;if(z<14)z=16;if(z3<14)z3=16.5;initPitch=58;}};"
                + "syncBtns();"
                + "var sc=document.createElement('script');sc.src='" + MAPLIBRE_JS + "';sc.async=true;"
                + "sc.onload=function(){start3d();};sc.onerror=function(){start2d();};"
                + "document.head.appendChild(sc);"
                + "setTimeout(function(){if(mode==='boot')start2d();},5000);"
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
