package com.valley.ubicate.service;

import com.valley.ubicate.push.*;
import java.util.*;
import java.sql.Timestamp;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class PushWorkerTest {
    @Test void sendsDataForCurrentBinding() throws Exception { run(null,"ENVIADO"); }
    @Test void retriesTemporaryFailures() throws Exception { run(new PushDeliveryException("UNAVAILABLE",120),"PENDIENTE"); }
    @Test void unregistersInvalidDevice() throws Exception { run(new PushDeliveryException("UNREGISTERED",0),"FALLIDO"); }
    private void run(Exception failure,String expected) throws Exception {
        JdbcTemplate jdbc=mock(JdbcTemplate.class);
        PlatformTransactionManager transactions=mock(PlatformTransactionManager.class);
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        PushTransport transport=mock(PushTransport.class);
        Map<String,Object> task=new HashMap<>();
        task.put("id",1L);task.put("usuario_id",7);task.put("estado","ENVIANDO");task.put("intentos",1);
        task.put("intento_id",UUID.randomUUID());task.put("vinculo_id",UUID.randomUUID());task.put("instalacion_id",UUID.randomUUID());
        task.put("categoria","RESERVA");task.put("evento","CREACION");task.put("titulo","Reserva confirmada");task.put("cuerpo","Espacio");
        task.put("notificacion_id",2);task.put("recurso_id",3);task.put("expira_en",Timestamp.from(Instant.now().plusSeconds(600)));
        when(jdbc.queryForList(anyString())).thenReturn(List.of(task),List.of());
        when(jdbc.queryForMap(anyString(),eq(1L))).thenReturn(task);
        when(jdbc.queryForList(anyString(),eq(1L))).thenReturn(List.of(Map.of("token","test-token","ttl",600L)));
        if(failure!=null)doThrow(failure).when(transport).enviar(anyString(),anyMap(),anyLong());
        new PushWorker(jdbc,transactions,transport).procesar();
        verify(transport).enviar(eq("test-token"),argThat(data -> data.get("version").equals("1") && Instant.parse(data.get("expiraEn")).isAfter(Instant.now())),eq(600L));
        verify(jdbc).update(contains("SET estado=?,error=?"),eq(expected),nullable(String.class),eq(1L),eq(task.get("intento_id")));
        if(failure instanceof PushDeliveryException e && e.code().equals("UNREGISTERED"))
            verify(jdbc).update(contains("activo=false"),eq(task.get("instalacion_id")),eq(task.get("vinculo_id")));
    }
}
