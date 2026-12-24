package com.axeci.smoothplayer;

import android.content.Context;
import java.util.*;

public class Lang {
    private static String forced = "auto";
    private static final Map<String, String[]> D = new HashMap<>();

    static {
        // key -> {ES, EN, ZH, PT}
        D.put("sub", new String[]{"Reproductor fluido • 60 FPS & MEMC", "Smooth player • 60 FPS & MEMC", "流畅播放器 • 60 FPS 与 MEMC", "Reprodutor fluido • 60 FPS & MEMC"});
        D.put("yt_desc", new String[]{"Explora y reproduce en FHD con fluidez", "Browse and play in smooth FHD", "流畅浏览并播放高清视频", "Explore e reproduza em FHD com fluidez"});
        D.put("videos", new String[]{"Videos", "Videos", "本地视频", "Vídeos"});
        D.put("videos_desc", new String[]{"Archivos del dispositivo", "Device video files", "设备中的视频文件", "Arquivos do dispositivo"});
        D.put("link", new String[]{"Enlace URL", "Web Link", "网址链接", "Link URL"});
        D.put("link_desc", new String[]{"Detector de videos web", "Web video sniffer", "网页视频嗅探器", "Detector de vídeos web"});
        D.put("settings", new String[]{"Ajustes", "Settings", "设置", "Configurações"});
        D.put("settings_desc", new String[]{"Tema, idioma y efectos", "Theme, language & effects", "主题、语言与特效", "Tema, idioma e efeitos"});
        D.put("st_title", new String[]{"Ajustes de SmoothPlayer", "SmoothPlayer Settings", "SmoothPlayer 设置", "Configurações do SmoothPlayer"});
        D.put("lang_lbl", new String[]{"Idioma", "Language", "语言", "Idioma"});
        D.put("light_mode", new String[]{"Modo claro (Liquid Glass)", "Light mode (Liquid Glass)", "浅色模式 (毛玻璃)", "Modo claro (Liquid Glass)"});
        D.put("on", new String[]{"Activado", "Enabled", "已开启", "Ativado"});
        D.put("off", new String[]{"Desactivado", "Disabled", "已关闭", "Desativado"});
        D.put("dark", new String[]{"Oscuro", "Dark", "深色", "Escuro"});
        D.put("glass_col", new String[]{"Color del Glass", "Glass Tint", "毛玻璃色调", "Cor do Glass"});
        D.put("wall", new String[]{"Fondo de inicio", "Home Wallpaper", "主页壁纸", "Papel de parede"});
        D.put("pick_img", new String[]{"Elegir imagen ›", "Choose image ›", "选择图片 ›", "Escolher imagem ›"});
        D.put("chg_img", new String[]{"Cambiar imagen ›", "Change image ›", "更换图片 ›", "Alterar imagem ›"});
        D.put("def_eff", new String[]{"Efecto por defecto", "Default Effect", "默认补帧效果", "Efeito padrão"});
        D.put("def_zoom", new String[]{"Zoom por defecto", "Default Aspect", "默认画面比例", "Zoom padrão"});
        D.put("def_fps", new String[]{"Estadísticas FPS al iniciar", "Show FPS Stats on start", "启动时显示帧率统计", "Estatísticas FPS ao iniciar"});
        D.put("quality", new String[]{"Calidad de video", "Video Quality", "视频画质", "Qualidade de vídeo"});
        D.put("fx_video", new String[]{"Efecto de video", "Video Effect", "视频补帧效果", "Efeito de vídeo"});
        D.put("color", new String[]{"Color", "Color", "色彩调节", "Cor"});
        D.put("contrast", new String[]{"Contraste", "Contrast", "对比度", "Contraste"});
        D.put("saturation", new String[]{"Saturación", "Saturation", "饱和度", "Saturação"});
        D.put("sharpness", new String[]{"Nitidez", "Sharpness", "锐度", "Nitidez"});
        D.put("reset", new String[]{"Restaurar", "Reset", "重置", "Restaurar"});
        D.put("recon", new String[]{"Reconstrucción IA", "AI Reconstruction", "画质重建", "Reconstrução IA"});
        D.put("recon_off", new String[]{"Off", "Off", "关闭", "Desativado"});
        D.put("recon_deblock", new String[]{"De-Block + Detalle", "De-Block + Detail", "去块效应 + 细节还原", "De-Block + Detalhe"});
        D.put("recon_temp", new String[]{"Temporal (MEMC + Detalle)", "Temporal (MEMC + Detail)", "时域降噪 + 细节重建", "Temporal (MEMC + Detalhe)"});
        D.put("screen_fit", new String[]{"Ajuste de pantalla", "Screen Fit", "画面适应", "Ajuste de tela"});
        D.put("stats_fps", new String[]{"Estadísticas FPS", "FPS Statistics", "帧率统计", "Estatísticas FPS"});
        D.put("local_vids", new String[]{"Videos locales", "Local Videos", "本地视频", "Vídeos locais"});
        D.put("hold", new String[]{"(Mantener)", "(Hold)", "(长按)", "(Segurar)"});
        D.put("cfg_stats", new String[]{"Configurar estadísticas", "Configure Statistics", "配置统计信息", "Configurar estatísticas"});
        D.put("memc_goal", new String[]{"Objetivo FPS MEMC", "MEMC Target FPS", "MEMC 目标帧率", "Meta FPS MEMC"});
        D.put("audio_trk", new String[]{"Audio", "Audio Track", "音轨", "Áudio"});
        D.put("sub_trk", new String[]{"Subtítulos", "Subtitles", "字幕", "Legendas"});
        D.put("auto_4f8f8b88", new String[]{"Error ExoPlayer", "Error ExoPlayer", "Error ExoPlayer", "Error ExoPlayer"});
        D.put("auto_53eb54eb", new String[]{"Subtítulo", "Subtítulo", "Subtítulo", "Subtítulo"});
        D.put("auto_a9e81aa8", new String[]{"Pista #", "Pista #", "Pista #", "Pista #"});
        D.put("auto_1737042d", new String[]{"Quitar fondo personalizado", "Quitar fondo personalizado", "Quitar fondo personalizado", "Quitar fondo personalizado"});
        D.put("auto_2aedfa03", new String[]{"Visibilidad del fondo: ", "Visibilidad del fondo: ", "Visibilidad del fondo: ", "Visibilidad del fondo: "});
        D.put("auto_a77cdd57", new String[]{"Nativo Off", "Nativo Off", "Nativo Off", "Nativo Off"});
        D.put("auto_3571a788", new String[]{"Generar", "Generar", "Generar", "Generar"});
        D.put("auto_3feffc9e", new String[]{"Multiplicador Generar", "Multiplicador Generar", "Multiplicador Generar", "Multiplicador Generar"});
        D.put("auto_de92bbe0", new String[]{"Español", "Español", "Español", "Español"});
        D.put("auto_0f7b93eb", new String[]{"Automático", "Automático", "Automático", "Automático"});
        D.put("auto_9dfa2304", new String[]{"Pantalla completa", "Pantalla completa", "Pantalla completa", "Pantalla completa"});
        D.put("auto_8121d562", new String[]{"Rosa Pixel", "Rosa Pixel", "Rosa Pixel", "Rosa Pixel"});
        D.put("auto_0282d58d", new String[]{"⚙  Menú", "⚙  Menú", "⚙  Menú", "⚙  Menú"});
        D.put("auto_b4ccea3d", new String[]{"Calidad", "Calidad", "Calidad", "Calidad"});
        D.put("auto_c48d52de", new String[]{"Cargando video...", "Cargando video...", "Cargando video...", "Cargando video..."});
        D.put("auto_e52743ac", new String[]{"☀ Brillo: ", "☀ Brillo: ", "☀ Brillo: ", "☀ Brillo: "});
        D.put("auto_98ff138d", new String[]{"🔊 Volumen: ", "🔊 Volumen: ", "🔊 Volumen: ", "🔊 Volumen: "});
        D.put("auto_9fb1aac5", new String[]{"Pérdida FPS: ", "Pérdida FPS: ", "Pérdida FPS: ", "Pérdida FPS: "});
        D.put("auto_436d7bb4", new String[]{"  •  Frames caídos: ", "  •  Frames caídos: ", "  •  Frames caídos: ", "  •  Frames caídos: "});
        D.put("auto_6d98e63c", new String[]{"Calidad: ", "Calidad: ", "Calidad: ", "Calidad: "});
        D.put("auto_523768e6", new String[]{"Códec: ", "Códec: ", "Códec: ", "Códec: "});
        D.put("auto_4893b513", new String[]{"  •  Audio: ", "  •  Audio: ", "  •  Audio: ", "  •  Audio: "});
        D.put("auto_42a9f922", new String[]{"  •  Búfer: ", "  •  Búfer: ", "  •  Búfer: ", "  •  Búfer: "});
        D.put("auto_9c45fb62", new String[]{"Motor: ", "Motor: ", "Motor: ", "Motor: "});
        D.put("auto_e41946c2", new String[]{"Gráfica: ", "Gráfica: ", "Gráfica: ", "Gráfica: "});
        D.put("auto_72a9718c", new String[]{"Estadísticas activas", "Estadísticas activas", "Estadísticas activas", "Estadísticas activas"});
        D.put("auto_1782db23", new String[]{"FPS Fuente / Salida", "FPS Fuente / Salida", "FPS Fuente / Salida", "FPS Fuente / Salida"});
        D.put("auto_b1438720", new String[]{"Pérdida de FPS y caídos", "Pérdida de FPS y caídos", "Pérdida de FPS y caídos", "Pérdida de FPS y caídos"});
        D.put("auto_7000f9e5", new String[]{"Calidad y resolución", "Calidad y resolución", "Calidad y resolución", "Calidad y resolución"});
        D.put("auto_db05fe50", new String[]{"Códec Video y Audio", "Códec Video y Audio", "Códec Video y Audio", "Códec Video y Audio"});
        D.put("auto_73db0c99", new String[]{"Bitrate y Búfer", "Bitrate y Búfer", "Bitrate y Búfer", "Bitrate y Búfer"});
        D.put("auto_6f553ef8", new String[]{"Motor activo (MEMC / GPU)", "Motor activo (MEMC / GPU)", "Motor activo (MEMC / GPU)", "Motor activo (MEMC / GPU)"});
        D.put("auto_aaa54ca0", new String[]{"Subtítulo no disponible", "Subtítulo no disponible", "Subtítulo no disponible", "Subtítulo no disponible"});
        D.put("auto_4ee5168e", new String[]{"60 FPS (Estándar)", "60 FPS (Estándar)", "60 FPS (Estándar)", "60 FPS (Estándar)"});
        D.put("auto_fdcbc912", new String[]{"144+ FPS (Máximo)", "144+ FPS (Máximo)", "144+ FPS (Máximo)", "144+ FPS (Máximo)"});
        D.put("auto_d55b6ad4", new String[]{"X4 (Máximo)", "X4 (Máximo)", "X4 (Máximo)", "X4 (Máximo)"});
        D.put("auto_206d7d58", new String[]{"Presiona atrás de nuevo para salir", "Presiona atrás de nuevo para salir", "Presiona atrás de nuevo para salir", "Presiona atrás de nuevo para salir"});
        D.put("auto_e28176e2", new String[]{"Español (Traducido auto)", "Español (Traducido auto)", "Español (Traducido auto)", "Español (Traducido auto)"});
        D.put("auto_0c4158cf", new String[]{"YouTube Video", "YouTube Video", "YouTube Video", "YouTube Video"});
        D.put("auto_26eb538a", new String[]{"Audio ", "Audio ", "Audio ", "Audio "});
        D.put("auto_5d1ccbca", new String[]{"Subtítulo ", "Subtítulo ", "Subtítulo ", "Subtítulo "});
        D.put("auto_ad1768f8", new String[]{"No se pudo cargar (", "No se pudo cargar (", "No se pudo cargar (", "No se pudo cargar ("});
        D.put("auto_327b9903", new String[]{"Video directo", "Video directo", "Video directo", "Video directo"});
        D.put("auto_df9bbd85", new String[]{"Enciende yt_bridge.py en Termux", "Enciende yt_bridge.py en Termux", "Enciende yt_bridge.py en Termux", "Enciende yt_bridge.py en Termux"});
        D.put("auto_a5194d4d", new String[]{"Mis Videos", "Mis Videos", "Mis Videos", "Mis Videos"});
        D.put("auto_92eb39a1", new String[]{"Cerrar", "Cerrar", "Cerrar", "Cerrar"});
        D.put("auto_d2b7578f", new String[]{"Pega o escribe el enlace web...", "Pega o escribe el enlace web...", "Pega o escribe el enlace web...", "Pega o escribe el enlace web..."});
        D.put("auto_7b788fb3", new String[]{"🛡️ Redirección bloqueada", "🛡️ Redirección bloqueada", "🛡️ Redirección bloqueada", "🛡️ Redirección bloqueada"});
        D.put("auto_1bbf98d8", new String[]{"mime=video", "mime=video", "mime=video", "mime=video"});
        D.put("auto_e60ae31f", new String[]{"VIDEO", "VIDEO", "VIDEO", "VIDEO"});
        D.put("auto_f4e62ee1", new String[]{"Reproduce un video en la web para detectarlo", "Reproduce un video en la web para detectarlo", "Reproduce un video en la web para detectarlo", "Reproduce un video en la web para detectarlo"});
        D.put("auto_41e9880d", new String[]{"Videos e historial (", "Videos e historial (", "Videos e historial (", "Videos e historial ("});
        D.put("auto_a96f30f0", new String[]{"Borrar", "Borrar", "Borrar", "Borrar"});
        D.put("auto_3512274f", new String[]{" • HISTORIAL", " • HISTORIAL", " • HISTORIAL", " • HISTORIAL"});
        D.put("auto_bf89f675", new String[]{"Inicio", "Inicio", "Inicio", "Inicio"});
        D.put("auto_da6f75b1", new String[]{"Buscar en YouTube", "Buscar en YouTube", "Buscar en YouTube", "Buscar en YouTube"});
        D.put("auto_d1ef184f", new String[]{"Cuenta", "Cuenta", "Cuenta", "Cuenta"});
        D.put("auto_374079ed", new String[]{"Cuenta de YouTube", "Cuenta de YouTube", "Cuenta de YouTube", "Cuenta de YouTube"});
        D.put("auto_12772fcc", new String[]{"Iniciar sesión ahora", "Iniciar sesión ahora", "Iniciar sesión ahora", "Iniciar sesión ahora"});
        D.put("auto_0f395b82", new String[]{"Cambiar cuenta de Google", "Cambiar cuenta de Google", "Cambiar cuenta de Google", "Cambiar cuenta de Google"});
        D.put("auto_4538a9cb", new String[]{"No se pudo cargar este video", "No se pudo cargar este video", "No se pudo cargar este video", "No se pudo cargar este video"});
        D.put("auto_5de04fbe", new String[]{"Cuenta de Google conectada", "Cuenta de Google conectada", "Cuenta de Google conectada", "Cuenta de Google conectada"});
        D.put("auto_b4e4adaf", new String[]{"Iniciar sesión en YouTube", "Iniciar sesión en YouTube", "Iniciar sesión en YouTube", "Iniciar sesión en YouTube"});
        D.put("no_tracks", new String[]{"Sin pistas disponibles", "No tracks available", "无可用轨道", "Nenhuma faixa disponível"});
    }

    public static void init(Context c) {
        try { forced = LiquidGlass.prefs(c).getString("app_lang", "auto"); } catch (Throwable ignored) {}
    }

    public static String getCode() {
        String l = forced;
        if ("auto".equals(l)) l = Locale.getDefault().getLanguage();
        if (l == null) return "es";
        l = l.toLowerCase(Locale.US);
        if (l.startsWith("en")) return "en";
        if (l.startsWith("zh")) return "zh";
        if (l.startsWith("pt")) return "pt";
        return "es";
    }

    public static void setCode(Context c, String code) {
        forced = code;
        LiquidGlass.prefs(c).edit().putString("app_lang", code).apply();
    }

    public static String t(String key) {
        String[] arr = D.get(key);
        if (arr == null) return key;
        String c = getCode();
        int idx = "en".equals(c) ? 1 : ("zh".equals(c) ? 2 : ("pt".equals(c) ? 3 : 0));
        return arr[idx];
    }
}
