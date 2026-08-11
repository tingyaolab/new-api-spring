package com.tingyao.ai.newapi.domain.relay.channel.openai;

import org.springframework.core.io.ByteArrayResource;
class NamedByteArrayResource extends ByteArrayResource {

    private final String filename;

    NamedByteArrayResource(byte[] byteArray, String filename) {
        super(byteArray);
        this.filename = filename;
    }

    @Override
    public String getFilename() {
        return filename;
    }
}
