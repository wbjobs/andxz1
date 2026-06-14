package org.onebusaway.android.ui.survey;

import android.content.Context;
import android.content.Intent;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import org.json.JSONArray;
import org.onebusaway.android.R;
import org.onebusaway.android.app.Application;
import org.onebusaway.android.io.elements.ObaStop;
import org.onebusaway.android.io.request.survey.ObaStudyRequest;
import org.onebusaway.android.io.request.survey.StudyRequestListener;
import org.onebusaway.android.io.request.survey.StudyRequestTask;
import org.onebusaway.android.io.request.survey.SurveyListener;
import org.onebusaway.android.io.request.survey.model.StudyResponse;
import org.onebusaway.android.io.request.survey.model.SubmitSurveyResponse;
import org.onebusaway.android.io.request.survey.submit.ObaSubmitSurveyRequest;
import org.onebusaway.android.io.request.survey.submit.SubmitSurveyRequestListener;
import org.onebusaway.android.ui.survey.utils.SurveyDbHelper;
import org.onebusaway.android.ui.survey.utils.SurveyUtils;
import org.onebusaway.android.ui.survey.utils.SurveyViewUtils;
import org.onebusaway.android.ui.survey.activities.SurveyWebViewActivity;
import org.onebusaway.android.ui.survey.adapter.SurveyAdapter;
import org.onebusaway.android.ui.survey.entity.Survey;
import org.onebusaway.android.ui.survey.model.SurveyDraft;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Manages the survey functionality, handling the retrieval, display, and submission of surveys.
 */
public class SurveyManager extends SurveyViewUtils implements SurveyActionsListener {
    private final Context context;
    private final StudyRequestListener studyRequestListener;
    private final SubmitSurveyRequestListener submitSurveyRequestListener;
    private StudyResponse mStudyResponse;
    // Holds the current survey index, determined by the survey location (stops, supported routes/stops, map)
    private int curSurveyIndex = 0;
    // Holds current survey ID
    private Integer curSurveyID;
    // Holds the survey view
    private final View surveyView;
    // Bottom sheet RecyclerView for surveys
    private RecyclerView bottomSheetSurveyRecyclerView;
    // Stores the update path after the hero question is submitted
    private String updateSurveyPath;
    // Bottom sheet dialog for displaying the remaining survey questions
    private BottomSheetDialog surveyBottomSheet;
    // true if from arrivals list false if survey in the map
    private final Boolean isVisibleOnStops;
    // Cur stop if the survey visible on the stops
    private ObaStop currentStop;
    // Stores external survey URL
    private String externalSurveyUrl = null;
    // true if we have a question as an external survey
    private Integer externalSurveyResult = 0;
    // true while the inline hero question/external-survey view is currently displayed (used for auto-save)
    private boolean heroDisplayed = false;

    public SurveyManager(Context context, View surveyView, Boolean isVisibleOnStops, SurveyListener surveyListener) {
        super(surveyView, context, surveyListener);
        this.context = context;
        this.studyRequestListener = surveyListener;
        this.submitSurveyRequestListener = surveyListener;
        this.surveyView = surveyView;
        this.isVisibleOnStops = isVisibleOnStops;
    }

    /**
     * Requests survey data from the server if surveys are enabled and should be displayed based on the current context.
     */
    public void requestSurveyData() {
        // Indicates whether the option to show available studies is enabled in preferences
        boolean areStudiesEnabled = Application.getPrefs().getBoolean(context.getString(R.string.preference_key_show_available_studies), true);
        boolean shouldShowSurvey = SurveyUtils.shouldShowSurveyView(context, isVisibleOnStops);

        if (!areStudiesEnabled || !shouldShowSurvey) return;

        ObaStudyRequest surveyRequest = ObaStudyRequest.newRequest(context);
        StudyRequestTask task = new StudyRequestTask(studyRequestListener);
        task.execute(surveyRequest);
        Log.d("SurveyManager", "Survey requested");
    }

    /**
     * Updates the UI with the current survey questions and handles external survey results.
     * - Handles the survey result type.
     * - Displays the hero question (first question in the list).
     */
    private void updateSurveyUI() {
        List<StudyResponse.Surveys.Questions> questionsList = getCurrentSurvey().getQuestions();
        externalSurveyResult = SurveyUtils.checkExternalSurvey(questionsList);
        Log.d("SurveyState", "External survey result: " + externalSurveyResult);

        handleSurveyResult(externalSurveyResult, questionsList);
        // Show the hero question
        showHeroQuestion(context, questionsList.get(0));
    }

    /**
     * Handles survey results based on the type of external survey.
     * - If the survey is external without a hero question, handle accordingly.
     * - If the survey is external with a hero question, handle accordingly.
     * - For other cases, handle as a default survey.
     *
     * @param externalSurveyResult The type of external survey detected.
     * @param questionsList        The list of survey questions.
     */
    private void handleSurveyResult(int externalSurveyResult, List<StudyResponse.Surveys.Questions> questionsList) {
        switch (externalSurveyResult) {
            case SurveyUtils.EXTERNAL_SURVEY_WITHOUT_HERO_QUESTION:
                handleExternalSurveyWithoutHero(questionsList);
                break;
            case SurveyUtils.EXTERNAL_SURVEY_WITH_HERO_QUESTION:
                handleExternalSurveyWithHero(questionsList);
                break;
            default:
                handleDefaultSurvey();
                break;
        }
    }

    /**
     * Handles the scenario where the external survey does not include a hero question.
     * - Displays the shared information and embedded data fields for the first question.
     * - Shows buttons for interacting with the external survey.
     *
     * @param questionsList The list of survey questions.
     */
    private void handleExternalSurveyWithoutHero(List<StudyResponse.Surveys.Questions> questionsList) {
        showSharedInfoDetailsTextView(context, questionsList.get(0).getContent().getEmbedded_data_fields(), SurveyUtils.EXTERNAL_SURVEY_WITHOUT_HERO_QUESTION);
        showExternalSurveyButtons();
        handleOpenExternalSurvey(questionsList.get(0).getContent().getUrl());
    }

    /**
     * Handles the scenario where the external survey includes a hero question.
     * - Sets the URL for the external survey.
     * - Displays the shared information and embedded data fields for the hero question.
     * - Shows buttons for interacting with the hero question and handles the next button logic.
     *
     * @param questionsList The list of survey questions.
     */
    private void handleExternalSurveyWithHero(List<StudyResponse.Surveys.Questions> questionsList) {
        externalSurveyUrl = questionsList.get(1).getContent().getUrl();
        showSharedInfoDetailsTextView(context, questionsList.get(1).getContent().getEmbedded_data_fields(), SurveyUtils.EXTERNAL_SURVEY_WITH_HERO_QUESTION);
        showHeroQuestionButtons();
        handleNextButton();
    }

    private void handleDefaultSurvey() {
        showHeroQuestionButtons();
        handleNextButton();
    }

    /**
     * Adds the survey view to the UI based on current conditions.
     * - If the survey is to be shown on stops, adds the survey view as a header to the arrivals list.
     * - Otherwise, makes the survey view visible.
     */
    private void addSurveyView() {
        if (!SurveyUtils.checkValidResponse(mStudyResponse) || curSurveyIndex == -1) return;
        if (isVisibleOnStops) {
            arrivalsList.addHeaderView(surveyView);
        } else {
            surveyView.setVisibility(View.VISIBLE);
        }
        updateSurveyUI();
        heroDisplayed = true;
    }

    /**
     * Submits the survey answers to the server.
     * - Validates the provided survey answers. If invalid, exits early.
     *
     * @param survey              The survey containing the answers to submit.
     * @param bottomSheetProgress The progress indicator view to show while submitting.
     * @param heroQuestion        True if the survey includes a hero question.
     */
    private void submitSurveyAnswers(StudyResponse.Surveys survey, View bottomSheetProgress, boolean heroQuestion) {
        if (!validateSurveyAnswers(survey, heroQuestion)) return;

        String userID = SurveyPreferences.getUserUUID(context);
        String apiUrl = getSubmitSurveyApiUrl(heroQuestion);

        // Reset `launchesUntilSurveyShown` for this session to trigger showing the next survey after the specified launch count
        SurveyUtils.launchesUntilSurveyShown = Integer.MAX_VALUE;

        if (bottomSheetProgress != null) {
            bottomSheetProgress.setVisibility(View.VISIBLE);
        }
        JSONArray surveyResponseBody = getFinalSurveyAnswersRequestBody(survey, heroQuestion);
        sendSurveySubmission(apiUrl, userID, survey.getId(), surveyResponseBody);
    }

    /**
     * Constructs the JSON request body for submitting survey answers.
     * - Uses the hero question-specific request body if the survey includes a hero question.
     * - Otherwise, constructs the request body for all survey questions.
     *
     * @param survey       The survey with the answers to submit.
     * @param heroQuestion True if the survey includes a hero question.
     * @return The JSON array representing the survey answers.
     */
    private JSONArray getFinalSurveyAnswersRequestBody(StudyResponse.Surveys survey, boolean heroQuestion) {
        if (heroQuestion) {
            return SurveyUtils.getSurveyAnswersRequestBody(survey.getQuestions().get(0), surveyView);
        } else {
            return SurveyUtils.getSurveyAnswersRequestBody(survey.getQuestions());
        }
    }

    /**
     * Validates the survey answers before submission.
     *
     * @param survey       The survey with the answers to validate.
     * @param heroQuestion True if the survey includes a hero question.
     * @return True if the survey answers are valid, false otherwise.
     */
    private boolean validateSurveyAnswers(StudyResponse.Surveys survey, boolean heroQuestion) {
        JSONArray surveyResponseBody = getFinalSurveyAnswersRequestBody(survey, heroQuestion);
        if (surveyResponseBody == null) {
            Toast.makeText(context, context.getString(R.string.please_complete_required_questions), Toast.LENGTH_SHORT).show();
            return false;
        }
        return true;
    }


    /**
     * Constructs the API URL for submitting survey responses based on if it's a hero question or not
     * - Returns the base API URL for surveys.
     * - Appends the update survey path to the URL if the survey have remaining questions for the next submission
     *
     * @param isHeroQuestion True if the survey includes a hero question.
     * @return apiURl
     */
    private String getSubmitSurveyApiUrl(boolean isHeroQuestion) {
        String baseUrl = Application.get().getCurrentRegion().getSidecarBaseUrl();
        String apiUrl = baseUrl + context.getString(R.string.submit_survey_api_endpoint);
        if (!isHeroQuestion && updateSurveyPath != null) {
            apiUrl += updateSurveyPath;
        }
        return apiUrl;
    }

    /**
     * Sends the survey submission to the specified API URL with the user's identifier and survey responses.
     *
     */
    private void sendSurveySubmission(String apiUrl, String userIdentifier, int surveyId, JSONArray requestBody) {
        showProgress();
        ObaSubmitSurveyRequest request = new ObaSubmitSurveyRequest.Builder(context, apiUrl)
                .setUserIdentifier(userIdentifier)
                .setSurveyId(surveyId)
                .setStopIdentifier(SurveyUtils.getCurrentStopIdentifier(currentStop, isVisibleOnStops))
                .setStopLatitude(SurveyUtils.getCurrentStopLatitude(currentStop, isVisibleOnStops))
                .setStopLongitude(SurveyUtils.getCurrentStopLongitude(currentStop, isVisibleOnStops))
                .setResponses(requestBody)
                .setListener(submitSurveyRequestListener).build();
        new Thread(request::call).start();
    }

    /**
     * Sets up the click listener for the "Next" button to submit the current survey.
     */
    private void handleNextButton() {
        nextButton.setOnClickListener(v -> submitSurveyAnswers(getCurrentSurvey(), null, true));
    }

    /**
     * Sets up the click listener for opening an external survey.
     *
     * @param url   The URL of the external survey.
     */
    private void handleOpenExternalSurvey(String url) {
        openExternalSurveyButton.setOnClickListener(view1 -> openExternalSurvey(url));
    }

    /**
     * Opens an external survey using the specified URL and embedded data.
     *
     * @param url  The URL of the external survey.
     */
    private void openExternalSurvey(String url) {
        ArrayList<String> embeddedDataList = getEmbeddedDataList();
        Intent intent = createOpenExternalSurveyIntent(url, embeddedDataList);
        // Persist a draft (hero answer + external-launch state) before leaving. The survey is marked
        // completed by the web view once the external page loads, not when it is merely launched.
        saveExternalSurveyDraft();
        context.startActivity(intent);
        // Remove the in-app survey view while the external survey is open, but keep it recoverable.
        handleRemoveSurvey();
    }

    /**
     * Retrieves the embedded data fields based on the external survey result.
     *
     * @return A list of embedded data fields for the current survey question.
     */
    private ArrayList<String> getEmbeddedDataList() {
        int questionIndex = (externalSurveyResult == SurveyUtils.EXTERNAL_SURVEY_WITH_HERO_QUESTION) ? 1 : 0;
        return getCurrentSurvey().getQuestions().get(questionIndex).getContent().getEmbedded_data_fields();
    }

    /**
     * Creates an intent to open the external survey in a web view activity with the provided URL and embedded data.
     *
     * @param url               The URL of the external survey.
     * @param embeddedDataList The list of embedded data fields to pass to the web view activity.
     * @return The intent configured to open the SurveyWebViewActivity.
     */
    private Intent createOpenExternalSurveyIntent(String url, ArrayList<String> embeddedDataList) {
        Intent intent = new Intent(context, SurveyWebViewActivity.class);
        intent.putExtra("url", url);
        // Pass the survey id so the web view can mark this survey completed once the page loads.
        intent.putExtra("survey_id", curSurveyID != null ? curSurveyID : -1);
        // If visible on stops, pass the current stop ID and route ID if available
        if (isVisibleOnStops && currentStop != null) {

            intent.putExtra("stop_id", currentStop.getId());

            String[] routeIds = currentStop.getRouteIds();

            if (routeIds != null && routeIds.length > 0) {
                intent.putStringArrayListExtra("route_ids", SurveyUtils.getRoutesIDList(routeIds));
            }
        }
        if (SurveyUtils.isValidEmbeddedDataList(embeddedDataList)) {
            intent.putStringArrayListExtra("embedded_data", embeddedDataList);
        }
        return intent;
    }

    /**
     * Initializes the submit button in the bottom sheet for the remaining questions.
     */
    private void setSubmitSurveyButton() {
        Button bottomSheetSubmitBtnTop = surveyBottomSheet.findViewById(R.id.submit_btn);
        Button bottomSheetSubmitBtnBottom = surveyBottomSheet.findViewById(R.id.submit_btn2);
        View bottomSheetProgress = surveyBottomSheet.findViewById(R.id.surveyProgress);
        if (bottomSheetSubmitBtnTop != null) {
            bottomSheetSubmitBtnTop.setOnClickListener(v -> submitSurveyAnswers(getCurrentSurvey(), bottomSheetProgress, false));
        }
        if (bottomSheetSubmitBtnBottom != null) {
            bottomSheetSubmitBtnBottom.setOnClickListener(v -> submitSurveyAnswers(getCurrentSurvey(), bottomSheetProgress, false));
        }
    }

    /**
     * Initializes the adapter for the survey BottomSheet RecyclerView.
     * Removes the hero question from the list before setting the adapter.
     *
     * @param context The context for the adapter.
     * @param recyclerView The RecyclerView to set the adapter on.
     */
    private void initSurveyAdapter(Context context, RecyclerView recyclerView) {
        List<StudyResponse.Surveys.Questions> surveyQuestions = getCurrentSurvey().getQuestions();
        surveyQuestions.remove(0); // Remove the hero question
        SurveyAdapter surveyAdapter = new SurveyAdapter(context, surveyQuestions);
        recyclerView.setAdapter(surveyAdapter);
    }

    private void showAllSurveyQuestions() {
        // The inline hero is replaced by the bottom sheet; auto-save now reads the remaining-question models.
        heroDisplayed = false;
        surveyBottomSheet = SurveyViewUtils.createSurveyBottomSheetDialog(context);
        initSurveyQuestionsBottomSheet(context);
        SurveyViewUtils.setupBottomSheetBehavior(surveyBottomSheet);
        SurveyViewUtils.setupBottomSheetCloseButton(context, surveyBottomSheet);
        setSubmitSurveyButton();
        surveyBottomSheet.show();
    }

    private boolean haveOnlyHeroQuestion() {
        int questionsSize = getCurrentSurvey().getQuestions().size();
        return questionsSize == 1;
    }

    private void initSurveyQuestionsBottomSheet(Context context) {
        if (!SurveyUtils.checkValidResponse(mStudyResponse)) return;

        if (!SurveyUtils.isSurveyValid(getCurrentSurvey())) {
            return;
        }

        bottomSheetSurveyRecyclerView = surveyBottomSheet.findViewById(R.id.recycleView);
        TextView surveyTitle = surveyBottomSheet.findViewById(R.id.surveyTitle);
        TextView surveyDescription = surveyBottomSheet.findViewById(R.id.surveyDescription);

        setSurveyTitleAndDescription(surveyTitle, surveyDescription, getCurrentSurvey());
        initSurveyBottomSheetRecyclerView(context);
    }

    private void initSurveyBottomSheetRecyclerView(Context context) {
        if (bottomSheetSurveyRecyclerView == null) return;
        bottomSheetSurveyRecyclerView.setLayoutManager(new LinearLayoutManager(context));
    }

    /**
     * Handles the survey response by updating the current survey index and ID.
     * If the response is valid, it sets the current survey index.
     * and adds the survey view if a valid survey index is valid != -1.
     *
     * @param response The survey response received.
     */
    public void onSurveyResponseReceived(StudyResponse response) {
        if (response == null) return;
        mStudyResponse = response;
        curSurveyIndex = SurveyUtils.getCurrentSurveyIndex(response, context, isVisibleOnStops, currentStop);

        Log.d("CurSurveyIndex", curSurveyIndex + " ");

        if (curSurveyIndex == -1) return;
        curSurveyID = getCurrentSurvey().getId();
        // Restore a saved draft (with priority) if one exists; otherwise show the survey fresh.
        if (restoreDraftIfPresent()) return;
        addSurveyView();
    }

    public void onSurveyResponseFail() {
        Log.d("SurveyManager", "Survey Fail");
    }

    /**
     * Handles the survey submission response.
     * @param response The submission response from the survey.
     */
    public void onSubmitSurveyResponseReceived(SubmitSurveyResponse response) {
        // Switch back to the main thread to update UI elements
        ContextCompat.getMainExecutor(context).execute(() -> {
            hideProgress();
            // Remaining-questions submission: this completes the survey (clear draft) and closes the sheet.
            if (updateSurveyPath != null) {
                handleCompleteSurvey();
                surveyBottomSheet.hide();
                Toast.makeText(context, R.string.submitted_successfully, Toast.LENGTH_LONG).show();
                return;
            }
            // Hero question was just submitted.
            // If an external survey follows the hero, open it (completion is recorded once it loads).
            if (externalSurveyResult == SurveyUtils.EXTERNAL_SURVEY_WITH_HERO_QUESTION) {
                handleExternalSurvey();
                return;
            }
            // Only a hero question: the survey is now complete.
            if (haveOnlyHeroQuestion()) {
                handleCompleteSurvey();
                return;
            }
            // Hero submitted with remaining questions: persist a "remaining" draft so the bottom sheet can be
            // restored later (without re-asking the hero), then display it.
            updateSurveyPath = response.getSurveyResponse().getId();
            saveRemainingQuestionsDraft();
            // Display the bottom sheet containing survey questions
            showAllSurveyQuestions();
            // Init survey question list
            initSurveyAdapter(context, bottomSheetSurveyRecyclerView);
        });
    }

    /**
     * Retrieves the current survey based on the current survey index.
     *
     * @return The `StudyResponse.Surveys` object representing the current survey.
     */
    private StudyResponse.Surveys getCurrentSurvey() {
        return mStudyResponse.getSurveys().get(curSurveyIndex);
    }


    /**
     * Handles the external survey open process after responding to a hero question.
     */

    private void handleExternalSurvey() {
        if (externalSurveyUrl == null) return;
        openExternalSurvey(externalSurveyUrl);
        // Reset state to the default survey type
        externalSurveyResult = SurveyUtils.DEFAULT_SURVEY;
    }

    /**
     * Marks the current survey as completed.
     * If the survey was visible in the stops view, it removes the corresponding hero question view from the arrivals list.
     */
    private void handleCompleteSurvey() {
        SurveyDbHelper.markSurveyAsCompletedOrSkipped(context, getCurrentSurvey(), SurveyDbHelper.SURVEY_COMPLETED);
        // Remove the survey view if it's visible on the arrivals list or map
        handleRemoveSurvey();
    }

    /**
     * Restores a saved in-progress draft for the current survey, if one exists.
     * For a "remaining" draft the bottom sheet is opened directly (the hero is not re-asked); for a
     * "hero" draft the inline view is rendered pre-filled.
     *
     * @return true when a draft was restored, false when the survey should be shown fresh.
     */
    private boolean restoreDraftIfPresent() {
        Survey draftRow = SurveyDbHelper.getSurveyDraft(context, curSurveyID);
        if (draftRow == null
                || draftRow.getState() != SurveyDbHelper.SURVEY_IN_PROGRESS
                || draftRow.getDraft_state() == null) {
            return false;
        }

        SurveyDraft draft = SurveyUtils.restoreDraftIntoQuestions(draftRow.getDraft_state(), getCurrentSurvey().getQuestions());
        if (draft == null) {
            return false;
        }

        updateSurveyPath = draft.getUpdatePath();
        externalSurveyResult = draft.getExternalPending();

        if ("remaining".equals(draft.getPhase())) {
            // Hero already submitted server-side; restore only the remaining-questions bottom sheet.
            showAllSurveyQuestions();
            initSurveyAdapter(context, bottomSheetSurveyRecyclerView);
            return true;
        }

        // Hero phase: render the inline view (pre-filled from the restored answers).
        addSurveyView();
        return true;
    }

    /**
     * Persists a "remaining" draft after the hero is submitted, capturing the server update path so the
     * bottom sheet can be restored later without re-asking the hero.
     */
    private void saveRemainingQuestionsDraft() {
        String draftJson = SurveyUtils.buildDraftJson("remaining", updateSurveyPath, externalSurveyResult, getCurrentSurvey().getQuestions());
        if (draftJson != null) {
            SurveyDbHelper.saveSurveyDraft(context, getCurrentSurvey(), draftJson);
        }
    }

    /**
     * Persists a draft when launching an external survey: the hero answer (if any) plus the external-launch
     * state, so the survey can be re-offered if the user returns before the external page loads.
     */
    private void saveExternalSurveyDraft() {
        StudyResponse.Surveys survey = getCurrentSurvey();
        if (externalSurveyResult == SurveyUtils.EXTERNAL_SURVEY_WITH_HERO_QUESTION) {
            captureHeroAnswer(survey.getQuestions().get(0));
        }
        String draftJson = SurveyUtils.buildDraftJson("hero", null, externalSurveyResult, survey.getQuestions());
        if (draftJson != null) {
            SurveyDbHelper.saveSurveyDraft(context, survey, draftJson);
        }
    }

    /**
     * Saves the current in-progress survey as a recoverable draft if one is displayed and not yet terminal.
     * Called from the host's onPause (auto-save) and when the user chooses "Remind me later".
     */
    public void persistDraftIfNeeded() {
        if (mStudyResponse == null || curSurveyIndex == -1 || !SurveyUtils.checkValidResponse(mStudyResponse)) {
            return;
        }
        StudyResponse.Surveys survey = getCurrentSurvey();

        // Remaining-questions phase: the bottom sheet is showing; the adapter already wrote answers to the models.
        if (surveyBottomSheet != null && surveyBottomSheet.isShowing()) {
            String draftJson = SurveyUtils.buildDraftJson("remaining", updateSurveyPath, externalSurveyResult, survey.getQuestions());
            if (draftJson != null) {
                SurveyDbHelper.saveSurveyDraft(context, survey, draftJson);
            }
            return;
        }

        // Inline hero phase: capture the current answer from the view and save only when it is non-empty.
        if (heroDisplayed) {
            StudyResponse.Surveys.Questions hero = survey.getQuestions().get(0);
            if (!captureHeroAnswer(hero)) {
                return;
            }
            String draftJson = SurveyUtils.buildDraftJson("hero", updateSurveyPath, externalSurveyResult, survey.getQuestions());
            if (draftJson != null) {
                SurveyDbHelper.saveSurveyDraft(context, survey, draftJson);
            }
        }
    }

    /**
     * Reads the current answer for the inline hero question from the survey view into its model.
     *
     * @param hero The hero question model to populate.
     * @return true if a non-empty answer was captured, false otherwise.
     */
    private boolean captureHeroAnswer(StudyResponse.Surveys.Questions hero) {
        String type = hero.getContent().getType();
        switch (type) {
            case SurveyUtils.RADIO_BUTTON_QUESTION: {
                String answer = SurveyUtils.getSelectedRadioButtonAnswer(surveyView);
                if (answer == null || answer.isEmpty()) return false;
                hero.setQuestionAnswer(answer);
                return true;
            }
            case SurveyUtils.TEXT_QUESTION: {
                String answer = SurveyUtils.getTextInputAnswer(surveyView);
                if (answer == null || answer.isEmpty()) return false;
                hero.setQuestionAnswer(answer);
                return true;
            }
            case SurveyUtils.CHECK_BOX_QUESTION: {
                List<String> answer = SurveyUtils.getSelectedCheckBoxAnswer(surveyView);
                if (answer == null || answer.isEmpty()) return false;
                hero.setMultipleAnswer(answer);
                return true;
            }
            default:
                return false;
        }
    }

    public void onSubmitSurveyFail() {
        hideProgress();
        Log.d("SubmitSurveyFail", curSurveyID + "");
    }

    /**
     * Sets the current stop only if the survey is visible at the stops.
     *
     * @param stop The current stop
     */
    public void setCurrentStop(ObaStop stop) {
        if (stop == null || !isVisibleOnStops) return;
        this.currentStop = stop;
        Log.d("CurrentStopID", currentStop.getId() + " ");
        Log.d("CurrentStopRoutes", Arrays.toString(currentStop.getRouteIds()));
    }

    /**
     * Removes the survey view from the arrivals list header if it is visible on stops.
     */
    private void handleRemoveSurvey() {
        heroDisplayed = false;
        if (arrivalsList != null && isVisibleOnStops) {
            arrivalsList.removeHeaderView(surveyView);
        }

        if (!isVisibleOnStops) {
            surveyView.setVisibility(View.GONE);
        }
        // Reset `launchesUntilSurveyShown` for this session to trigger showing the next survey after the specified launch count
        SurveyUtils.launchesUntilSurveyShown = Integer.MAX_VALUE;
    }

    /**
     * Handles skipping the survey.
     * The survey will be marked as skipped in the database with a state value of 2
     * indicating it was not completed by the user and should be skipped.
     */
    @Override
    public void onSkipSurvey() {
        handleRemoveSurvey();
        SurveyDbHelper.markSurveyAsCompletedOrSkipped(context, getCurrentSurvey(), SurveyDbHelper.SURVEY_SKIPPED);
    }

    /**
     * Handles the logic for postponing the survey reminder.
     */
    @Override
    public void onRemindMeLater() {
        // Persist any in-progress answer as a draft so the survey reappears (prioritized) on the next eligible
        // cycle, instead of applying a global multi-day suppression.
        persistDraftIfNeeded();
        handleRemoveSurvey();
    }

    @Override
    public void onCancelSurvey() {
        // By default will dismiss the survey dialog
    }
}
