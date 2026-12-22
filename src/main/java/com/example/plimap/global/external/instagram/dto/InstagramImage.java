package com.example.plimap.global.external.instagram.dto;

import org.springframework.http.MediaType;

public record InstagramImage(byte[] content, MediaType contentType) {
}
