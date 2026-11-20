package com.valley.ubicate.enums;

//@esteban moreno
//estados temporales de una sesion del horario personal; se calculan en cada
//consulta con la hora de Bogota y no se guardan en la base de datos
public enum EstadoSesionHorario {
    PROXIMA,
    EN_CURSO,
    FINALIZADA,
    PROGRAMADA
}
