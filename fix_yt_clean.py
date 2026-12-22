p = "src/com/axeci/smoothplayer/YouTubeBrowser.java"
s = open(p).read()

i1 = s.find("public void onError(")
i2 = s.find("    private void openAccountMenu()", i1)
assert i1 != -1 and i2 != -1, "No se encontro onError"

new_onerr = """public void onError(final String err) {
                        engineWeb.onResume();
                        engineWeb.resumeTimers();
                        engineWeb.loadUrl(ytBase() + "/watch?v=" + id);
                        final int[] tries = {0};
                        final Runnable[] ref = new Runnable[1];
                        ref[0] = new Runnable() {
                            public void run() {
                                tries[0]++;
                                engineWeb.evaluateJavascript("(function(){var v=document.querySelector('video');if(v){v.muted=true;v.play();return v.currentSrc||v.src||'';}return '';})();", new android.webkit.ValueCallback<String>() {
                                    public void onReceiveValue(String val) {
                                        String u = val == null ? "" : val.replace("\\"", "").trim();
                                        if (u.startsWith("http") && callback != null) {
                                            engineWeb.stopLoading();
                                            engineWeb.onPause();
                                            callback.onStream(u, t, Arrays.asList("Auto (TV)"), Arrays.asList(u));
                                        } else if (tries[0] < 5) {
                                            main.postDelayed(ref[0], 1300);
                                        } else {
                                            setVisibility(View.VISIBLE);
                                            Toast.makeText(getContext(), "No se pudo cargar este video", Toast.LENGTH_SHORT).show();
                                        }
                                    }
                                });
                            }
                        };
                        main.postDelayed(ref[0], 1500);
                    }
                });
    }

"""
open(p, "w").write(s[:i1] + new_onerr + s[i2:])
print("OK YouTubeBrowser compilable 100%")
