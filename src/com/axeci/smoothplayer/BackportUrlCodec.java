package com.axeci.smoothplayer;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.Charset;

public class BackportUrlCodec {
    public static String decode(String s, Charset charset) {
        if (s == null) return null;
        try {
            return URLDecoder.decode(s, charset != null ? charset.name() : "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return s;
        }
    }

    public static String decode(String s, String enc) throws UnsupportedEncodingException {
        return URLDecoder.decode(s, enc);
    }

    public static String encode(String s, Charset charset) {
        if (s == null) return null;
        try {
            return URLEncoder.encode(s, charset != null ? charset.name() : "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return s;
        }
    }

    public static String encode(String s, String enc) throws UnsupportedEncodingException {
        return URLEncoder.encode(s, enc);
    }
}
