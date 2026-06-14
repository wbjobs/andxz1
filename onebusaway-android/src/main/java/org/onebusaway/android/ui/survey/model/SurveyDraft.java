package org.onebusaway.android.ui.survey.model;

/**
 * Lightweight holder describing the restorable state of an in-progress survey draft.
 *
 * <ul>
 *     <li>{@code phase = "hero"} – the inline hero question has not been submitted yet; restore the inline view.</li>
 *     <li>{@code phase = "remaining"} – the hero was already submitted server-side; restore only the bottom sheet
 *     (do not re-ask the hero) and resubmit the remaining answers via {@code updatePath}.</li>
 * </ul>
 *
 * {@code externalPending} mirrors the {@code SurveyUtils.EXTERNAL_SURVEY_*} value (0 when there is no external survey).
 */
public class SurveyDraft {
    private final String phase;
    private final String updatePath;
    private final int externalPending;

    public SurveyDraft(String phase, String updatePath, int externalPending) {
        this.phase = phase;
        this.updatePath = updatePath;
        this.externalPending = externalPending;
    }

    public String getPhase() {
        return phase;
    }

    public String getUpdatePath() {
        return updatePath;
    }

    public int getExternalPending() {
        return externalPending;
    }
}
