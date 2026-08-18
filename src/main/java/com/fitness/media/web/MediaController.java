package com.fitness.media.web;

import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.media.api.MediaFacade;
import com.fitness.media.api.MediaViewLink;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.ForbiddenException;
import com.fitness.shared.error.NotFoundException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The only two things this module exposes over HTTP, both scoped to the owner:
 *
 * <pre>
 * GET    /api/v1/media/{fileId}/link   a fifteen-minute view link for your own file
 * DELETE /api/v1/media/{fileId}        remove your own file
 * </pre>
 *
 * <p><strong>There is deliberately no {@code POST /media/upload-link} here.</strong> Every purpose
 * needs context this module does not have and must not have: a video needs an active trainer, a
 * message image needs conversation membership, an exercise image needs an administrator. An endpoint
 * issuing upload links directly to a browser would let a client walk straight past
 * {@code workout}'s trainer check and its per-session and per-month counts — which is precisely the
 * bypass docs/11 §11.5 is built to prevent. The same operation exists as
 * {@link MediaFacade#requestUpload}, reached in-process by whichever module has already authorised
 * the context.
 *
 * <p>Reading a link is different: owning a file is the whole of the permission, and this module can
 * check that by itself. A trainer watching a client's video does not come here — they go through
 * {@code workout}, which asks {@code coaching} first.
 */
@RestController
@RequestMapping("/api/{version}/media")
@RequiredArgsConstructor
public class MediaController {

    private final MediaFacade media;
    private final CurrentUserProvider currentUsers;

    /** 404 rather than 403 for somebody else's file: an identifier reveals nothing by being probed. */
    @GetMapping(path = "/{fileId}/link", version = "1")
    public MediaViewLink link(@PathVariable UUID fileId) {
        return media.viewLink(fileId, requireVerifiedUser().userId())
                .orElseThrow(() -> new NotFoundException(
                        ErrorCode.MEDIA_FILE_NOT_FOUND, "The file was not found"));
    }

    @DeleteMapping(path = "/{fileId}", version = "1")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID fileId) {
        media.delete(fileId, requireVerifiedUser().userId());
    }

    private CurrentUser requireVerifiedUser() {
        CurrentUser user = currentUsers.requireCurrentUser();
        if (!user.emailVerified()) {
            throw new ForbiddenException(
                    ErrorCode.EMAIL_NOT_VERIFIED, "A verified email address is required");
        }
        return user;
    }
}
