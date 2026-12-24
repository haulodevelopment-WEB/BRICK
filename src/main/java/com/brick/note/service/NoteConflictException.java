package com.brick.note.service;

import com.brick.note.dto.NoteDtos.NoteResponse;
import lombok.Getter;

@Getter
public class NoteConflictException extends RuntimeException {
    private final NoteResponse latest;

    public NoteConflictException(String message, NoteResponse latest) {
        super(message);
        this.latest = latest;
    }
}
