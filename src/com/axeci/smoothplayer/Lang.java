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
        D.put("off", new String[]{"Desactivado", "Off", "关闭", "Desativado"});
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
        D.put("stats_fps", new String[]{"Estadísticas FPS", "FPS Statistics", "帧率统计", "Estatísticas de FPS"});
        D.put("local_vids", new String[]{"Videos locales", "Local Videos", "本地视频", "Vídeos locais"});
        D.put("hold", new String[]{"{Mantener}", "{Hold}", "{长按}", "{Segurar}"});
        D.put("cfg_stats", new String[]{"Configurar estadísticas", "Configure Statistics", "配置统计信息", "Configurar estatísticas"});
        D.put("memc_goal", new String[]{"Objetivo FPS MEMC", "MEMC Target FPS", "MEMC 目标帧率", "Meta FPS MEMC"});
        D.put("audio_trk", new String[]{"Audio", "Audio", "音频", "Áudio"});
        D.put("sub_trk", new String[]{"Subtítulos", "Subtitles", "字幕", "Legendas"});
        D.put("auto_4f8f8b88", new String[]{"Error ExoPlayer", "ExoPlayer Error", "ExoPlayer 错误", "Erro do ExoPlayer"});
        D.put("auto_53eb54eb", new String[]{"Subtítulo", "Subtitle", "字幕", "Legenda"});
        D.put("auto_a9e81aa8", new String[]{"Pista #", "Track #", "轨道 #", "Faixa #"});
        D.put("auto_1737042d", new String[]{"Quitar fondo personalizado", "Remove custom wallpaper", "移除自定义壁纸", "Remover papel de parede personalizado"});
        D.put("auto_2aedfa03", new String[]{"Visibilidad del fondo: ", "Wallpaper visibility: ", "壁纸可见度：", "Visibilidade do fundo: "});
        D.put("auto_a77cdd57", new String[]{"Nativo Off", "Native Off", "原生关闭", "Nativo Desligado"});
        D.put("auto_3571a788", new String[]{"Generar", "Generate", "生成", "Gerar"});
        D.put("auto_3feffc9e", new String[]{"Multiplicador Generar", "Generate Multiplier", "生成倍增器", "Multiplicador Gerar"});
        D.put("auto_de92bbe0", new String[]{"Español", "Spanish", "西班牙语", "Espanhol"});
        D.put("auto_0f7b93eb", new String[]{"Automático", "Automatic", "自动", "Automático"});
        D.put("auto_9dfa2304", new String[]{"Pantalla completa", "Full screen", "全屏", "Tela cheia"});
        D.put("auto_8121d562", new String[]{"Rosa Pixel", "Pixel Pink", "像素粉", "Rosa Pixel"});
        D.put("auto_0282d58d", new String[]{"⚙  Menú", "⚙  Menú", "⚙  Menú", "⚙  Menú"});
        D.put("auto_b4ccea3d", new String[]{"Calidad", "Quality", "画质", "Qualidade"});
        D.put("auto_c48d52de", new String[]{"Cargando video...", "Loading video...", "正在加载视频...", "Carregando vídeo..."});
        D.put("auto_e52743ac", new String[]{"☀ Brillo: ", "☀ Brightness: ", "☀ 亮度：", "☀ Brilho: "});
        D.put("auto_98ff138d", new String[]{"🔊 Volumen: ", "🔊 Volume: ", "🔊 音量：", "🔊 Volume: "});
        D.put("auto_9fb1aac5", new String[]{"Pérdida FPS: ", "FPS Loss: ", "丢帧：", "Perda de FPS: "});
        D.put("auto_436d7bb4", new String[]{"  •  Frames caídos: ", "  •  Dropped frames: ", "  •  丢帧数：", "  •  Quadros perdidos: "});
        D.put("auto_6d98e63c", new String[]{"Calidad: ", "Quality: ", "画质：", "Qualidade: "});
        D.put("auto_523768e6", new String[]{"Códec: ", "Codec: ", "编解码器：", "Codec: "});
        D.put("auto_4893b513", new String[]{"  •  Audio: ", "  •  Audio: ", "  •  Audio: ", "  •  Audio: "});
        D.put("auto_42a9f922", new String[]{"  •  Búfer: ", "  •  Buffer: ", "  •  缓冲：", "  •  Buffer: "});
        D.put("auto_9c45fb62", new String[]{"Motor: ", "Engine: ", "引擎：", "Motor: "});
        D.put("auto_e41946c2", new String[]{"Gráfica: ", "Graphics: ", "图形：", "Gráficos: "});
        D.put("auto_72a9718c", new String[]{"Estadísticas activas", "Active statistics", "已启用统计", "Estatísticas ativas"});
        D.put("auto_1782db23", new String[]{"FPS Fuente / Salida", "Source / Output FPS", "源 / 输出帧率", "FPS Origem / Saída"});
        D.put("auto_b1438720", new String[]{"Pérdida de FPS y caídos", "FPS loss & dropped frames", "丢帧与帧率下降", "Perda de FPS e quadros perdidos"});
        D.put("auto_7000f9e5", new String[]{"Calidad y resolución", "Quality & resolution", "画质与分辨率", "Qualidade e resolução"});
        D.put("auto_db05fe50", new String[]{"Códec Video y Audio", "Video & Audio Codec", "视频与音频编解码器", "Codec de Vídeo e Áudio"});
        D.put("auto_73db0c99", new String[]{"Bitrate y Búfer", "Bitrate & Buffer", "码率与缓冲", "Taxa de bits e Buffer"});
        D.put("auto_6f553ef8", new String[]{"Motor activo (MEMC / GPU)", "Active Engine (MEMC / GPU)", "活动引擎 (MEMC / GPU)", "Motor ativo (MEMC / GPU)"});
        D.put("auto_aaa54ca0", new String[]{"Subtítulo no disponible", "Subtitle unavailable", "字幕不可用", "Legenda indisponível"});
        D.put("auto_4ee5168e", new String[]{"60 FPS (Estándar)", "60 FPS (Standard)", "60 FPS (标准)", "60 FPS (Padrão)"});
        D.put("auto_fdcbc912", new String[]{"144+ FPS (Máx)", "144+ FPS (Maximum)", "144+ FPS (最高)", "144+ FPS (Máx)"});
        D.put("auto_d55b6ad4", new String[]{"X4 (Máx)", "X4 (Maximum)", "X4 (最高)", "X4 (Máx)"});
        D.put("auto_206d7d58", new String[]{"Presiona atrás de nuevo para salir", "Press back again to exit", "再按一次返回键退出", "Pressione voltar novamente para sair"});
        D.put("auto_e28176e2", new String[]{"Español (Traducido auto)", "Spanish (Auto-translated)", "西班牙语 (自动翻译)", "Espanhol (Traduzido auto)"});
        D.put("auto_0c4158cf", new String[]{"YouTube Video", "YouTube Video", "YouTube Video", "YouTube Video"});
        D.put("auto_26eb538a", new String[]{"Audio ", "Audio ", "音频 ", "Áudio "});
        D.put("auto_5d1ccbca", new String[]{"Subtítulo ", "Subtitle ", "字幕 ", "Legenda "});
        D.put("auto_ad1768f8", new String[]{"No se pudo cargar (", "Could not load (", "无法加载 (", "Não foi possível carregar ("});
        D.put("auto_327b9903", new String[]{"Video directo", "Direct video", "直接视频", "Vídeo direto"});
        D.put("auto_df9bbd85", new String[]{"Enciende yt_bridge.py en Termux", "Start yt_bridge.py in Termux", "在 Termux 中启动 yt_bridge.py", "Inicie yt_bridge.py no Termux"});
        D.put("auto_a5194d4d", new String[]{"Mis Videos", "My Videos", "我的视频", "Meus Vídeos"});
        D.put("auto_92eb39a1", new String[]{"Cerrar", "Close", "关闭", "Fechar"});
        D.put("auto_d2b7578f", new String[]{"Pega o escribe el enlace web...", "Paste or type web link...", "粘贴或输入网页链接...", "Cole ou digite o link da web..."});
        D.put("auto_7b788fb3", new String[]{"🛡️ Redirección bloqueada", "🛡️ Redirección bloqueada", "🛡️ Redirección bloqueada", "🛡️ Redirección bloqueada"});
        D.put("auto_1bbf98d8", new String[]{"mime=video", "mime=video", "mime=video", "mime=video"});
        D.put("auto_e60ae31f", new String[]{"VIDEO", "VIDEO", "VIDEO", "VIDEO"});
        D.put("auto_f4e62ee1", new String[]{"Reproduce un video en la web para detectarlo", "Play a video on the web to detect it", "在网页上播放视频以检测", "Reproduza um vídeo na web para detectá-lo"});
        D.put("auto_41e9880d", new String[]{"Videos e historial (", "Videos & history (", "视频与历史记录 (", "Vídeos e histórico ("});
        D.put("auto_a96f30f0", new String[]{"Borrar", "Clear", "清除", "Limpar"});
        D.put("auto_3512274f", new String[]{" • HISTORIAL", " • HISTORIAL", " • HISTORIAL", " • HISTORIAL"});
        D.put("auto_bf89f675", new String[]{"Inicio", "Home", "首页", "Início"});
        D.put("auto_da6f75b1", new String[]{"Buscar en YouTube", "Search YouTube", "在 YouTube 上搜索", "Pesquisar no YouTube"});
        D.put("auto_d1ef184f", new String[]{"Cuenta", "Account", "账号", "Conta"});
        D.put("auto_374079ed", new String[]{"Cuenta de YouTube", "YouTube Account", "YouTube 账号", "Conta do YouTube"});
        D.put("auto_12772fcc", new String[]{"Iniciar sesión ahora", "Sign in now", "立即登录", "Entrar agora"});
        D.put("auto_0f395b82", new String[]{"Cambiar cuenta de Google", "Switch Google account", "切换 Google 账号", "Trocar conta do Google"});
        D.put("auto_4538a9cb", new String[]{"No se pudo cargar este video", "Could not load this video", "无法加载此视频", "Não foi possível carregar este vídeo"});
        D.put("auto_5de04fbe", new String[]{"Cuenta de Google conectada", "Google account connected", "已连接 Google 账号", "Conta do Google conectada"});
        D.put("auto_b4e4adaf", new String[]{"Iniciar sesión en YouTube", "Sign in to YouTube", "登录 YouTube", "Entrar no YouTube"});
        D.put("ex_0", new String[]{"Modo claro (Liquid Glass)", "Light mode (Liquid Glass)", "浅色模式 (毛玻璃)", "Modo claro (Liquid Glass)"});
        D.put("ex_1", new String[]{"Modo oscuro (Liquid Glass)", "Dark mode (Liquid Glass)", "深色模式 (毛玻璃)", "Modo escuro (Liquid Glass)"});
        D.put("ex_2", new String[]{"Quitar fondo personalizado", "Remove custom wallpaper", "移除自定义壁纸", "Remover papel de parede personalizado"});
        D.put("ex_3", new String[]{"Visibilidad del fondo: ", "Wallpaper visibility: ", "壁纸可见度：", "Visibilidade do fundo: "});
        D.put("ex_4", new String[]{"Multiplicador Generar", "Generate Multiplier", "生成倍增器", "Multiplicador Gerar"});
        D.put("ex_5", new String[]{"Idioma", "Language", "语言", "Idioma"});
        D.put("ex_6", new String[]{"Rosa Pixel", "Pixel Pink", "像素粉", "Rosa Pixel"});
        D.put("ex_7", new String[]{"Nativo Off", "Native Off", "原生关闭", "Nativo Desligado"});
        D.put("ex_8", new String[]{"Pantalla completa", "Full screen", "全屏", "Tela cheia"});
        D.put("ex_9", new String[]{"Mis Videos", "My Videos", "我的视频", "Meus Vídeos"});
        D.put("ex_10", new String[]{"Cerrar", "Close", "关闭", "Fechar"});
        D.put("ex_11", new String[]{"Menú", "Menu", "菜单", "Menu"});
        D.put("ex_12", new String[]{"Inicio", "Home", "首页", "Início"});
        D.put("ex_13", new String[]{"Buscar en YouTube", "Search YouTube", "在 YouTube 上搜索", "Pesquisar no YouTube"});
        D.put("ex_14", new String[]{"Cuenta", "Account", "账号", "Conta"});
        D.put("ex_15", new String[]{"FPS Fuente / Salida", "Source / Output FPS", "源 / 输出帧率", "FPS Origem / Saída"});
        D.put("ex_16", new String[]{"Pérdida de FPS y caídos", "FPS loss & dropped frames", "丢帧与帧率下降", "Perda de FPS e quadros perdidos"});
        D.put("ex_17", new String[]{"Calidad y resolución", "Quality & resolution", "画质与分辨率", "Qualidade e resolução"});
        D.put("ex_18", new String[]{"Códec Video y Audio", "Video & Audio Codec", "视频与音频编解码器", "Codec de Vídeo e Áudio"});
        D.put("ex_19", new String[]{"Bitrate y Búfer", "Bitrate & Buffer", "码率与缓冲", "Taxa de bits e Buffer"});
        D.put("ex_20", new String[]{"Motor activo (MEMC / GPU)", "Active Engine (MEMC / GPU)", "活动引擎 (MEMC / GPU)", "Motor ativo (MEMC / GPU)"});
        D.put("ex_21", new String[]{"Pega o escribe el enlace web...", "Paste or type web link...", "粘贴或输入网页链接...", "Cole ou digite o link da web..."});
        D.put("ex_22", new String[]{"Pega un enlace web en la barra superior y reproduce el video para detectarlo", "Paste a web link in the top bar and play the video to detect it", "在顶部栏粘贴网页链接并播放视频以检测", "Cole um link da web na barra superior e reproduza o vídeo para detectá-lo"});
        D.put("acc_0", new String[]{"Rosa Pixel", "Pixel Pink", "像素粉", "Rosa Pixel"});
        D.put("acc_1", new String[]{"Azul Cielo", "Sky Blue", "天空蓝", "Azul Céu"});
        D.put("acc_2", new String[]{"Verde Esmeralda", "Emerald Green", "祖母绿", "Verde Esmeralda"});
        D.put("acc_3", new String[]{"Naranja Solar", "Solar Orange", "日落橙", "Laranja Solar"});
        D.put("acc_4", new String[]{"Morado Neón", "Neon Purple", "霓虹紫", "Roxo Neon"});
        D.put("acc_5", new String[]{"Blanco Cristal", "Crystal White", "水晶白", "Branco Cristal"});
        D.put("interp", new String[]{"Interpolar", "Interpolate", "插帧", "Interpolar"});
        D.put("interp120", new String[]{"Interpolar 120fps", "Interpolate 120fps", "120fps 插帧", "Interpolar 120fps"});
        D.put("menu_btn", new String[]{"⚙ Menú", "⚙ Menu", "⚙ 菜单", "⚙ Menu"});
        D.put("fps_72", new String[]{"72 FPS (Cine 3x)", "72 FPS (Cinema 3x)", "72 FPS (电影 3x)", "72 FPS (Cinema 3x)"});
        D.put("fps_90", new String[]{"90 FPS (Fluido)", "90 FPS (Smooth)", "90 FPS (流畅)", "90 FPS (Fluido)"});
        D.put("fps_100", new String[]{"100 FPS (Alto)", "100 FPS (High)", "100 FPS (高帧率)", "100 FPS (Alto)"});
        D.put("fps_120", new String[]{"120 FPS (Ultra)", "120 FPS (Ultra)", "120 FPS (极致)", "120 FPS (Ultra)"});
        D.put("fps_60_hold", new String[]{"60 FPS (Mantener)", "60 FPS (Hold)", "60 FPS (长按)", "60 FPS (Segurar)"});
        D.put("st_src", new String[]{"Fuente: ", "Source: ", "源：", "Origem: "});
        D.put("st_out", new String[]{" • Salida: ", " • Output: ", " • 输出：", " • Saída: "});
        D.put("st_gfx", new String[]{"Gráfica: ", "Graphics: ", "图形：", "Gráficos: "});
        D.put("fit_orig", new String[]{"Original", "Original", "原始比例", "Original"});
        D.put("fit_zoom", new String[]{"Zoom", "Zoom", "缩放裁剪", "Zoom"});
        D.put("sniffer_empty", new String[]{"Pega un enlace web en la barra superior\ny reproduce el video para detectarlo", "Paste a web link in the top bar\nand play the video to detect it", "在顶部栏粘贴网页链接\n并播放视频以检测", "Cole um link da web na barra superior\ne reproduza o vídeo para detectá-lo"});
        D.put("ios_glass", new String[]{"Liquid Glass", "Liquid Glass", "液态玻璃 (Liquid Glass)", "Liquid Glass"});
        D.put("glass_frosted", new String[]{"Esmerilado", "Frosted", "磨砂玻璃", "Fosco"});
        D.put("glass_lens", new String[]{"Lente 3D", "3D Lens", "3D 透镜", "Lente 3D"});
        D.put("lg_edit", new String[]{"Personalizar Liquid Glass", "Customize Liquid Glass", "跪态玻理", "Personalizar Liquid Glass"});
        D.put("lg_refract", new String[]{"Refracción de borde", "Edge Refraction", "边优折抄", "Refração de borda"});
        D.put("lg_blur", new String[]{"Desenfoque (Esmerilado)", "Blur (Frosted)", "模泊 (磨砂)", "Desfoque (Fosco)"});
        D.put("lg_spec", new String[]{"Brillo especular", "Specular Highlight", "高光反射", "Brilho especular"});
        D.put("lg_tint", new String[]{"Opacidad del cristal", "Glass Opacity", "玻璃不透明度", "Opacidade do vidro"});
        D.put("lg_radius", new String[]{"Curvatura de esquinas", "Corner Radius", "圆*)弹度", "Curvatura dos cantos"});
        D.put("lg_reset", new String[]{"Restaurar valores", "Reset defaults", "恢夏默认", "Restaurar padrões"});
        D.put("rot_menu", new String[]{"Orientación y giro", "Orientation & Rotation", "方向与旋转", "Orientação e rotação"});
        D.put("rot_auto", new String[]{"Giro automático del reproductor", "Player auto-rotation", "播放器自动旋转", "Rotação automática do player"});
        D.put("rot_def", new String[]{"Orientación al abrir", "Default opening orientation", "打开时的默认方向", "Orientação ao abrir"});
        D.put("rot_sys", new String[]{"Igual que el dispositivo", "Match device", "跟随设备", "Igual ao dispositivo"});
        D.put("rot_land_l", new String[]{"Horizontal izquierda", "Landscape Left", "横向左旋", "Paisagem esquerda"});
        D.put("rot_land_r", new String[]{"Horizontal derecha", "Landscape Right", "横向右旋", "Paisagem direita"});
        D.put("rot_port", new String[]{"Vertical", "Portrait", "竖屏", "Retrato"});
        D.put("player_btn", new String[]{"Reproductor", "Player", "播放器", "Reprodutor"});
        D.put("player_desc", new String[]{"Abrir vista de reproducción", "Open player view", "打开播放界面", "Abrir tela do player"});
        D.put("solid_mode", new String[]{"Modo Sólido / Degradado", "Solid / Gradient Mode", "纯色/渐变模式", "Modo Sólido / Gradiente"});
        D.put("grad_enable", new String[]{"Activar degradado", "Enable gradient", "启用渐变", "Ativar gradiente"});
        D.put("grad_start", new String[]{"Color inicial", "Start color", "起始颜色", "Cor inicial"});
        D.put("grad_end", new String[]{"Color final", "End color", "结束颜色", "Cor final"});
        D.put("grad_angle", new String[]{"Ángulo del degradado", "Gradient angle", "渐变角度", "Ângulo do gradiente"});
        D.put("solid_alpha", new String[]{"Transparencia del color", "Color transparency", "颜色透明度", "Transparência da cor"});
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
