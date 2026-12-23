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
        D.put("settings_desc", new String[]{"Efectos, idioma, Liquid Glass y fondo", "Effects, language, Liquid Glass & wallpaper", "效果、语言、毛玻璃与壁纸", "Efeitos, idioma, Liquid Glass e fundo"});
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
