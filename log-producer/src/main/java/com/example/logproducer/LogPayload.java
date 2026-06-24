package com.example.logproducer;

record LogPayload(String timestamp, String ip, String method, String path, int status) {
    String toJson() {
        return "{\"timestamp\":\"" + timestamp
            + "\",\"ip\":\"" + ip
            + "\",\"method\":\"" + method
            + "\",\"path\":\"" + path
            + "\",\"status\":" + status
            + "}";
    }
}
