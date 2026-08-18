package com.fitness.media.internal.service;

import static com.fitness.media.internal.service.MediaFixtures.megabytes;
import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.media.api.MediaPurpose;
import com.fitness.media.api.MediaUploadRequest;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * docs/11 §11.3, and the rule from §5 of the brief that changing a limit is a configuration change
 * and never a code change.
 *
 * <p>Every case here is the same test twice: the documented default accepts something, and a
 * configuration that says otherwise refuses the same thing. If any limit were a constant in code, the
 * second half would fail.
 */
class MediaRulesTest {

    @Test
    void theDocumentedDefaultsAcceptAnOrdinaryPhoneVideo() {
        MediaRules rules = new MediaRules(MediaFixtures.defaults());

        assertThat(rules.refuse(MediaUploadRequest.video("video/mp4", megabytes(40), 42)))
                .isEmpty();
    }

    @Test
    void aVideoOverTheDurationLimitIsRefusedWithItsOwnReason() {
        MediaRules rules = new MediaRules(MediaFixtures.defaults());

        assertThat(rules.refuse(MediaUploadRequest.video("video/mp4", megabytes(10), 61)))
                .get()
                .extracting(MediaRules.Refusal::kind)
                .isEqualTo(MediaRules.Refusal.Kind.DURATION);
    }

    @Test
    void aVideoOverTheSizeLimitIsRefusedWithItsOwnReason() {
        MediaRules rules = new MediaRules(MediaFixtures.defaults());

        assertThat(rules.refuse(MediaUploadRequest.video("video/mp4", megabytes(101), 30)))
                .get()
                .extracting(MediaRules.Refusal::kind)
                .isEqualTo(MediaRules.Refusal.Kind.SIZE);
    }

    @Test
    void aFormatOutsideTheAllowedListIsRefusedWithItsOwnReason() {
        MediaRules rules = new MediaRules(MediaFixtures.defaults());

        assertThat(rules.refuse(MediaUploadRequest.video("video/x-matroska", megabytes(10), 30)))
                .get()
                .extracting(MediaRules.Refusal::kind)
                .isEqualTo(MediaRules.Refusal.Kind.CONTENT_TYPE);
    }

    /** The three refusals are distinguishable, so a client can say which limit was hit. */
    @Test
    void theThreeRefusalsAreDifferentFromEachOther() {
        MediaRules rules = new MediaRules(MediaFixtures.defaults());

        assertThat(List.of(
                        kindOf(rules.refuse(MediaUploadRequest.video("video/mp4", megabytes(10), 61))),
                        kindOf(rules.refuse(MediaUploadRequest.video("video/mp4", megabytes(101), 30))),
                        kindOf(rules.refuse(MediaUploadRequest.video("video/avi", megabytes(10), 30)))))
                .doesNotHaveDuplicates();
    }

    /**
     * §5 of the brief asks for exactly this check: set a limit to one and watch the second upload
     * fail, with nothing recompiled.
     */
    @Test
    void aDurationLimitLoweredInConfigurationTakesEffect() {
        MediaUploadRequest twoSeconds = MediaUploadRequest.video("video/mp4", megabytes(1), 2);

        assertThat(new MediaRules(MediaFixtures.defaults()).refuse(twoSeconds)).isEmpty();
        assertThat(new MediaRules(MediaFixtures.withVideoDurationSec(1)).refuse(twoSeconds))
                .get()
                .extracting(MediaRules.Refusal::kind)
                .isEqualTo(MediaRules.Refusal.Kind.DURATION);
    }

    @Test
    void aSizeLimitLoweredInConfigurationTakesEffect() {
        MediaUploadRequest twoMegabytes = MediaUploadRequest.video("video/mp4", megabytes(2), 10);

        assertThat(new MediaRules(MediaFixtures.defaults()).refuse(twoMegabytes)).isEmpty();
        assertThat(new MediaRules(MediaFixtures.withVideoSizeMb(1)).refuse(twoMegabytes))
                .get()
                .extracting(MediaRules.Refusal::kind)
                .isEqualTo(MediaRules.Refusal.Kind.SIZE);
    }

    @Test
    void theAllowedFormatListIsConfigurationRatherThanCode() {
        MediaUploadRequest webm = MediaUploadRequest.video("video/webm", megabytes(10), 30);

        assertThat(new MediaRules(MediaFixtures.defaults()).refuse(webm)).isEmpty();
        assertThat(new MediaRules(MediaFixtures.withVideoContentTypes(List.of("video/mp4")))
                        .refuse(webm))
                .get()
                .extracting(MediaRules.Refusal::kind)
                .isEqualTo(MediaRules.Refusal.Kind.CONTENT_TYPE);
    }

    @Test
    void aVideoUploadMustSayHowLongItIs() {
        MediaRules rules = new MediaRules(MediaFixtures.defaults());

        assertThat(rules.refuse(new MediaUploadRequest(
                        MediaPurpose.WORKOUT_VIDEO, "video/mp4", megabytes(10), null)))
                .get()
                .extracting(MediaRules.Refusal::kind)
                .isEqualTo(MediaRules.Refusal.Kind.DURATION);
    }

    @Test
    void anImageIsCheckedAgainstTheImageLimits() {
        MediaRules rules = new MediaRules(MediaFixtures.defaults());

        assertThat(rules.refuse(
                        MediaUploadRequest.image(MediaPurpose.PROFILE_PHOTO, "image/png", megabytes(9))))
                .isEmpty();
        assertThat(rules.refuse(
                        MediaUploadRequest.image(MediaPurpose.PROFILE_PHOTO, "image/png", megabytes(11))))
                .get()
                .extracting(MediaRules.Refusal::kind)
                .isEqualTo(MediaRules.Refusal.Kind.SIZE);
        assertThat(rules.refuse(
                        MediaUploadRequest.image(MediaPurpose.MESSAGE_IMAGE, "video/mp4", megabytes(1))))
                .get()
                .extracting(MediaRules.Refusal::kind)
                .isEqualTo(MediaRules.Refusal.Kind.CONTENT_TYPE);
    }

    /** docs/11 §11.3: only videos expire. A profile photograph vanishing after ninety days is a bug. */
    @Test
    void onlyVideosHaveARetention() {
        MediaRules rules = new MediaRules(MediaFixtures.defaults());

        assertThat(rules.retentionFor(MediaPurpose.WORKOUT_VIDEO)).isEqualTo(Duration.ofDays(90));
        assertThat(rules.retentionFor(MediaPurpose.PROFILE_PHOTO)).isNull();
        assertThat(rules.retentionFor(MediaPurpose.EXERCISE_IMAGE)).isNull();
        assertThat(rules.retentionFor(MediaPurpose.MESSAGE_IMAGE)).isNull();
    }

    @Test
    void theRetentionComesFromConfigurationToo() {
        assertThat(new MediaRules(MediaFixtures.withRetentionDays(30))
                        .retentionFor(MediaPurpose.WORKOUT_VIDEO))
                .isEqualTo(Duration.ofDays(30));
    }

    /** A content type is compared case-insensitively; a phone that shouts is still uploading an mp4. */
    @Test
    void aContentTypeIsMatchedWithoutRegardToCase() {
        MediaRules rules = new MediaRules(MediaFixtures.defaults());

        assertThat(rules.refuse(MediaUploadRequest.video("VIDEO/MP4", megabytes(10), 30))).isEmpty();
    }

    private static MediaRules.Refusal.Kind kindOf(Optional<MediaRules.Refusal> refusal) {
        return refusal.orElseThrow().kind();
    }
}
