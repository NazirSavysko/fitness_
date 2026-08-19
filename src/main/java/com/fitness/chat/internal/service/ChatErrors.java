package com.fitness.chat.internal.service;

import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.ForbiddenException;
import com.fitness.shared.error.NotFoundException;

/**
 * The refusals of this module, in one place.
 *
 * <p>Almost all of them are 404. docs/31 item 37 says there is no way to find a person and message
 * them; a 403 on somebody else's conversation would be exactly that missing feature, delivered by
 * accident — probe identifiers until one answers differently and you have a directory.
 */
final class ChatErrors {

    private ChatErrors() {
    }

    static NotFoundException conversationNotFound() {
        return new NotFoundException(
                ErrorCode.CONVERSATION_NOT_FOUND, "The conversation was not found");
    }

    static NotFoundException messageNotFound() {
        return new NotFoundException(ErrorCode.MESSAGE_NOT_FOUND, "The message was not found");
    }

    static NotFoundException commentNotFound() {
        return new NotFoundException(ErrorCode.COMMENT_NOT_FOUND, "The comment was not found");
    }

    /** docs/09 §9.5: a blocked account freezes the conversation rather than closing it. */
    static ForbiddenException conversationReadOnly() {
        return new ForbiddenException(
                ErrorCode.CONVERSATION_READ_ONLY,
                "This conversation is read only while the collaboration is suspended");
    }

    static ForbiddenException trainerOnlyComment() {
        return new ForbiddenException(
                ErrorCode.COMMENT_TRAINER_ONLY,
                "Only the active trainer may comment; your own notes belong on the session itself");
    }

    static ForbiddenException notYourMessage() {
        return new ForbiddenException(
                ErrorCode.MESSAGE_NOT_YOURS, "Only the sender may delete a message");
    }

    static BadRequestException attachmentNotConfirmed() {
        return new BadRequestException(
                ErrorCode.ATTACHMENT_NOT_CONFIRMED,
                "Every image must finish uploading before the message can be sent");
    }

    static BadRequestException attachmentUnavailable() {
        return new BadRequestException(
                ErrorCode.ATTACHMENT_UNAVAILABLE, "File storage refused the image");
    }

    static BadRequestException invalidReference(String detail) {
        return new BadRequestException(ErrorCode.MESSAGE_REFERENCE_INVALID, detail);
    }

    static BadRequestException validation(String detail) {
        return new BadRequestException(ErrorCode.VALIDATION_FAILED, detail);
    }
}
