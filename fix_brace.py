pm = "src/com/axeci/smoothplayer/MainActivity.java"
mc = open(pm, encoding="utf-8").read()
old_bad = """            String subTxt = "";
            LinearLayout row = LiquidGlass.makeRow(this, i == sel ? "✓" : "  ", items[i], subTxt, new View.OnClickListener(){public void onClick(View v){cb.accept(idx);d.dismiss();}});
            card.addView(row);"""
new_good = """            LinearLayout row = LiquidGlass.makeRow(this, i == sel ? "✓" : "  ", items[i], "", new View.OnClickListener(){public void onClick(View v){cb.accept(idx);d.dismiss();}});
            card.addView(row);
        }"""
assert old_bad in mc, "No se encontro old_bad"
open(pm, "w", encoding="utf-8").write(mc.replace(old_bad, new_good, 1))
print("OK Llave restaurada")
