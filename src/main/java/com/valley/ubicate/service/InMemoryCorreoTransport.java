package com.valley.ubicate.service;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Transporte de correo en memoria usado con el perfil {@code test}: captura
 * los mensajes para poder asertar destinatario, copia y contenido sin tocar la
 * red. También permite simular fallos de envío.
 */
public class InMemoryCorreoTransport implements CorreoTransport {

    private final List<CorreoMensaje> enviados = new CopyOnWriteArrayList<>();
    private final AtomicInteger intentos = new AtomicInteger();
    private volatile boolean fallar;
    private volatile java.util.function.Consumer<CorreoMensaje> observador;

    @Override
    public void enviar(CorreoMensaje mensaje) throws Exception {
        intentos.incrementAndGet();
        // se notifica antes de guardar para que las pruebas puedan observar el
        // estado de la base de datos en el mismo instante del envío
        java.util.function.Consumer<CorreoMensaje> actual = observador;
        if (actual != null) {
            actual.accept(mensaje);
        }
        if (fallar) {
            throw new IllegalStateException("Fallo simulado de correo (perfil test)");
        }
        enviados.add(mensaje);
    }

    public void observar(java.util.function.Consumer<CorreoMensaje> consumer) {
        this.observador = consumer;
    }

    public List<CorreoMensaje> enviados() {
        return List.copyOf(enviados);
    }

    public int intentos() {
        return intentos.get();
    }

    public void fallar(boolean valor) {
        this.fallar = valor;
    }

    public void limpiar() {
        enviados.clear();
        intentos.set(0);
        fallar = false;
        observador = null;
    }
}
