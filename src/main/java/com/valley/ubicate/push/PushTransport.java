package com.valley.ubicate.push;
import java.util.Map;
public interface PushTransport {
    void enviar(String token, Map<String,String> datos, long ttlSeconds) throws Exception;
}
