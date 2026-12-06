package com.onlydive.onlydive.model;

import lombok.Getter;

@Getter
public enum ImageDirectoryEnum {
    SPOT("/spot"),
    USER("/user");

    private final String directory;

    ImageDirectoryEnum(String directory) {
        this.directory = directory;
    }
}
