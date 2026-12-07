package com.valley.ubicate.push;
/** Provider-independent error; never carries a device token in its message. */
public class PushDeliveryException extends Exception {
    private final String code;
    private final long retryAfterSeconds;
    public PushDeliveryException(String code, long retryAfterSeconds) { super(code);this.code=code;this.retryAfterSeconds=retryAfterSeconds; }
    public String code() {return code;}
    public long retryAfterSeconds() {return retryAfterSeconds;}
}
