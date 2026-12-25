import re

phd = "src/com/axeci/smoothplayer/HomeDashboard.java"
hdc = open(phd, encoding="utf-8").read()

# 1. Guardar ytCard como campo y agregar focusDefaultTile() para control remoto en TV
hdc = hdc.replace(
    "private LinearLayout contentCol;",
    "private LinearLayout contentCol;\n    private LinearLayout ytCard;",
    1
)
hdc = hdc.replace(
    "LinearLayout ytCard = makeTile(ctx, \"▶\", \"YouTube\",",
    "ytCard = makeTile(ctx, \"▶\", \"YouTube\",",
    1
)
focus_fn = """    public void focusDefaultTile() {
        postDelayed(new Runnable() {
            public void run() {
                if (getVisibility() == VISIBLE && ytCard != null) {
                    ytCard.setFocusable(true);
                    ytCard.setFocusableInTouchMode(true);
                    ytCard.requestFocus();
                }
            }
        }, 80);
    }
"""
if "focusDefaultTile()" not in hdc:
    hdc = hdc.replace("    public void refreshUI()", focus_fn + "\n    public void refreshUI()", 1)

# 2. Reemplazar las 3 filas viejas de Ajustes (def_mode, def_gen_mult, def_recon) por def_fg y def_nedi
hdc = re.sub(
    r'\s*final String\[\] modes = \{.*?\}\);\s*int defMult = sp\.getInt\("def_gen_mult".*?\}\);\s*',
    '\n',
    hdc,
    count=1,
    flags=re.DOTALL
)

old_recon = """        final String[] recons = {Lang.t("recon_off"), Lang.t("recon_deblock"), Lang.t("recon_temp")};
        int defRec = sp.getInt("def_recon", 0) % recons.length;
        card.addView(LiquidGlass.makeRow(ctx, "✨", Lang.t("recon"), recons[defRec] + " ›", new View.OnClickListener() {
            public void onClick(View v) {
                int nx = (sp.getInt("def_recon", 0) + 1) % recons.length;
                sp.edit().putInt("def_recon", nx).apply();
                d.dismiss(); showSettingsDialog();
            }
        }));"""

new_defaults = """        final String[] fgDefs = {"Off", "2× (60 FPS)", "Auto (120Hz / 60Hz TV)"};
        int curFgDef = Math.min(2, sp.getInt("def_fg", 0));
        card.addView(LiquidGlass.makeRow(ctx, "⚡", "Frame Generation por defecto", fgDefs[curFgDef] + " ›", new View.OnClickListener() {
            public void onClick(View v) {
                int nx = (sp.getInt("def_fg", 0) + 1) % fgDefs.length;
                sp.edit().putInt("def_fg", nx).apply();
                d.dismiss(); if (actions != null) actions.onThemeOrDefaultsChanged(); showSettingsDialog();
            }
        }));
        final String[] nediDefs = {"Off", "NEDI Normal", "NEDI Alto"};
        int curNediDef = Math.min(2, sp.getInt("def_nedi", 0));
        card.addView(LiquidGlass.makeRow(ctx, "✨", "Mejorar Imagen por defecto", nediDefs[curNediDef] + " ›", new View.OnClickListener() {
            public void onClick(View v) {
                int nx = (sp.getInt("def_nedi", 0) + 1) % nediDefs.length;
                sp.edit().putInt("def_nedi", nx).apply();
                d.dismiss(); if (actions != null) actions.onThemeOrDefaultsChanged(); showSettingsDialog();
            }
        }));"""

assert old_recon in hdc, "No se encontro old_recon"
hdc = hdc.replace(old_recon, new_defaults, 1)

open(phd, "w", encoding="utf-8").write(hdc)
print("OK Paso 1/2 (HomeDashboard: foco TV en ytCard + valores por defecto de Frame Generation y NEDI)")
