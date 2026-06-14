package org.onebusaway.android.ui.survey.utils;

import android.content.Context;
import android.util.Log;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.onebusaway.android.R;
import org.onebusaway.android.app.Application;
import org.onebusaway.android.donations.DonationsManager;
import org.onebusaway.android.io.elements.ObaStop;
import org.onebusaway.android.io.request.survey.model.StudyResponse;
import org.onebusaway.android.ui.survey.SurveyPreferences;
import org.onebusaway.android.ui.survey.model.SurveyDraft;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

/**
 * Utility class for managing and processing surveys within the application.
 */
public class SurveyUtils {
    // Number of app launches required to show the survey
    public static int launchesUntilSurveyShown = 3;
    public static int remindMeLaterDays = 3;

    public static final String CHECK_BOX_QUESTION = "checkbox";
    public static final String RADIO_BUTTON_QUESTION = "radio";
    public static final String LABEL = "label";
    public static final String EXTERNAL_SURVEY = "external_survey";
    public static final String TEXT_QUESTION = "text";

    public static final int DEFAULT_SURVEY = 0;
    public static final int EXTERNAL_SURVEY_WITHOUT_HERO_QUESTION = 1;
    public static final int EXTERNAL_SURVEY_WITH_HERO_QUESTION = 2;


    public static String USER_ID = "user_id";
    public static String REGION_ID = "region_id";
    public static String ROUTE_ID = "route_id";
    public static String STOP_ID = "stop_id";
    public static String CURRENT_LOCATION = "current_location";
    public static String RECENT_STOP_IDS = "recent_stop_ids";


    /**
     * Retrieves the answers from selected checkboxes in the provided view.
     *
     * @param view The view containing the checkboxes.
     * @return A list of selected checkbox answers as Strings.
     */
    public static List<String> getSelectedCheckBoxAnswer(View view) {
        LinearLayout container = view.findViewById(R.id.checkBoxContainer);

        List<String> selectedItems = new ArrayList<>();
        for (int i = 0; i < container.getChildCount(); i++) {

            if (container.getChildAt(i) instanceof CheckBox) {
                CheckBox checkBox = (CheckBox) container.getChildAt(i);

                if (checkBox.isChecked()) {
                    selectedItems.add(checkBox.getText().toString());
                }
            }
        }
        return selectedItems;
    }

    /**
     * Retrieves the answer from the selected radio button in the provided view.
     *
     * @param view The view containing the RadioGroup.
     * @return The text of the selected radio button, or an empty String if none is selected.
     */
    public static String getSelectedRadioButtonAnswer(View view) {
        RadioGroup radioGroup = view.findViewById(R.id.radioGroup);
        int selectedId = radioGroup.getCheckedRadioButtonId();
        // Return an empty string if no radio button is selected.
        if (selectedId == -1) {
            return "";
        }
        RadioButton selectedRadioButton = radioGroup.findViewById(selectedId);
        return selectedRadioButton.getText().toString();
    }

    /**
     * Retrieves the text input answer from an EditText in the provided view.
     *
     * @param surveyView The view containing the EditText.
     * @return The text from the EditText, trimmed of leading and trailing whitespace.
     */
    public static String getTextInputAnswer(View surveyView) {
        EditText answerEditText = surveyView.findViewById(R.id.editText);
        return answerEditText.getText().toString().trim();
    }


    /**
     * Returns the index of the first uncompleted survey in the list, based on visibility settings.
     *
     * @param studyResponse   The study response containing the list of surveys.
     * @param context         The context used to access local data.
     * @param isVisibleOnStop Indicates whether the survey view is related to stops.
     * @return The zero-based index of the current survey, or -1 if all surveys are completed or filtered out.
     */
    public static Integer getCurrentSurveyIndex(StudyResponse studyResponse, Context context, Boolean isVisibleOnStop, ObaStop currentStop) {
        List<StudyResponse.Surveys> surveys = studyResponse.getSurveys();
        if (surveys == null) return -1;

        int alwaysVisibleIndex = -1;
        int oneTimeSurveyIndex = -1;

        for (int index = 0; index < surveys.size(); index++) {
            StudyResponse.Surveys survey = surveys.get(index);

            Boolean showQuestionOnStops = survey.getShow_on_stops();
            Boolean showQuestionOnMaps = survey.getShow_on_map();
            Boolean alwaysVisible = survey.getAlways_visible();
            Boolean allowMultipleResponses = survey.getAllows_multiple_responses();

            List<String> visibleStopsList = survey.getVisible_stop_list();
            List<String> visibleRouteList = survey.getVisible_route_list();

            if (survey.getQuestions().isEmpty()) continue;

            // Skip this survey if it shouldn't be shown on either map or stops
            if (!Boolean.TRUE.equals(showQuestionOnStops) && !Boolean.TRUE.equals(showQuestionOnMaps)) {
                continue;
            }

            if (isVisibleOnStop) {
                // Skip if the survey is not meant for stops
                if (!Boolean.TRUE.equals(showQuestionOnStops)) continue;
                // Check for if survey available for the current stop
                boolean showSurvey = showSurvey(currentStop, visibleStopsList, visibleRouteList);
                if (!showSurvey) continue;
            } else {
                // Skip if the survey is not meant for maps
                if (!Boolean.TRUE.equals(showQuestionOnMaps)) continue;
            }

            int surveyState = SurveyDbHelper.getSurveyState(context, survey.getId());

            // Drafts win: a survey with a restorable in-progress draft is shown (and restored) first.
            if (surveyState == SurveyDbHelper.SURVEY_IN_PROGRESS) {
                return index;
            }

            // Completed or skipped surveys are suppressed.
            boolean isSurveyDone = surveyState == SurveyDbHelper.SURVEY_COMPLETED
                    || surveyState == SurveyDbHelper.SURVEY_SKIPPED;

            if (Boolean.TRUE.equals(alwaysVisible)) {
                if (Boolean.TRUE.equals(allowMultipleResponses)) {
                    // Always visible and multiple responses allowed, show always unless a one-time survey exists
                    alwaysVisibleIndex = index;
                } else {
                    // Always visible but single response only, show if not completed/skipped
                    if (!isSurveyDone) {
                        return index;
                    }
                }
            } else {
                // Normal behavior: Show if not completed/skipped
                if (!isSurveyDone) {
                    oneTimeSurveyIndex = index;
                }
            }
        }

        return oneTimeSurveyIndex != -1 ? oneTimeSurveyIndex : alwaysVisibleIndex;
    }

    /**
     * Determines whether to show a survey for the given stop based on the provided visible stops and routes lists.
     *
     * @param currentStop      The current stop for which the survey visibility is being checked.
     * @param visibleStopsList A list of stop IDs where the survey should be shown. Can be null.
     * @param visibleRouteList A list of route IDs where the survey should be shown. Can be null.
     * @return true if the survey should be shown for the current stop, otherwise false.
     */
    private static boolean showSurvey(ObaStop currentStop, List<String> visibleStopsList, List<String> visibleRouteList) {
        if (currentStop == null || currentStop.getId() == null) return false;
        // If both visibleStopsList and visibleRouteList are null, show the survey by default.
        if (visibleRouteList == null && visibleStopsList == null) {
            return true;
        }

        // If visibleStopsList is not null, show the survey if the current stop's ID is in the list.
        if (visibleStopsList != null && visibleStopsList.contains(currentStop.getId())) {
            return true;
        }

        // If visibleRouteList is not empty, check if any of the current stop's route IDs are in the list.
        // If a match is found, show the survey.
        if (visibleRouteList != null) {
            for (String routeID : currentStop.getRouteIds()) {
                if (visibleRouteList.contains(routeID)) {
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * Extracts answers from a question view and constructs a JSON array as a request body.
     *
     * @param questions    The survey questions containing metadata.
     * @param questionView The view containing the user's answer.
     * @return A JSON array representing the request body, or null if no valid answer is found.
     */
    public static JSONArray getSurveyAnswersRequestBody(StudyResponse.Surveys.Questions questions, View questionView) {
        JSONArray requestBody = new JSONArray();

        // Extract the answer from the question view
        String questionAnswer = getHeroQuestionAnswers(questions.getContent().getType(), questionView);

        // If the answer is empty or invalid, return null
        if (questionAnswer.isEmpty() || questionAnswer.equals("[]")) {
            return null;
        }

        try {
            // Create a JSON object to hold the question data and the answer
            JSONObject data = new JSONObject();
            data.put("question_id", questions.getId());
            data.put("question_type", questions.getContent().getType());
            data.put("question_label", questions.getContent().getLabel_text());
            data.put("answer", questionAnswer);

            // Add the JSON object to the request body array
            requestBody.put(data);
        } catch (JSONException e) {
            Log.e("JSON Parsing Error", "Failed to create JSON object: " + e.getMessage());
        }

        return requestBody;
    }


    /**
     * Generates a JSON array representing the survey answers request body from a list of questions.
     *
     * @param questionsList A list of SurveyResponse.Surveys.Questions objects containing the survey questions.
     * @return A JSONArray containing the answers for the survey questions.
     */
    public static JSONArray getSurveyAnswersRequestBody(List<StudyResponse.Surveys.Questions> questionsList) {
        return getAllSurveyQuestionAnswers(questionsList);
    }

    /**
     * Retrieves the answers for all survey questions except the hero question.
     *
     * @param questionsList A list of survey questions to extract answers from.
     * @return A JSON array representing the request body, or null if not all questions are answered.
     */
    public static JSONArray getAllSurveyQuestionAnswers(List<StudyResponse.Surveys.Questions> questionsList) {
        // Ensure all questions are answered before processing
        if (!checkAllQuestionsAnswered(questionsList)) {
            return null;
        }

        JSONArray requestBody = new JSONArray();

        for (StudyResponse.Surveys.Questions question : questionsList) {
            try {
                String questionType = question.getContent().getType();
                String questionAnswer = question.getQuestionAnswer();

                // Skip "label" and "extern survey" type questions as they don't require an answer
                if (questionType.equals(LABEL) || questionType.equals(EXTERNAL_SURVEY)) {
                    continue;
                }

                // Create a JSON object to represent the question and its answer
                JSONObject data = new JSONObject();
                data.put("question_id", question.getId());
                data.put("question_type", questionType);
                data.put("question_label", question.getContent().getLabel_text());

                // Handle multiple answers for "checkbox" type questions
                if (questionType.equals("checkbox")) {
                    questionAnswer = question.getMultipleAnswer().toString();
                }

                data.put("answer", questionAnswer);

                // Add the question data to the request body array
                requestBody.put(data);
            } catch (JSONException e) {
                Log.e("Survey Parsing Error", "Failed to parse survey question: " + e.getMessage());
            }
        }

        return requestBody;
    }

    /**
     * Checks if all survey questions in the list have been answered.
     *
     * @param questionsList A list of survey questions to check.
     * @return true if all questions are answered, false otherwise.
     */
    public static boolean checkAllQuestionsAnswered(List<StudyResponse.Surveys.Questions> questionsList) {
        for (StudyResponse.Surveys.Questions question : questionsList) {
            Boolean isAnswerRequired = question.isRequired();
            String questionType = question.getContent().getType();

            // Skip validating the question answer if it's optional
            if (!isAnswerRequired) {
                continue;
            }

            switch (questionType) {
                case CHECK_BOX_QUESTION:
                    if (question.getMultipleAnswer() == null) {
                        return false;
                    }
                    break;

                case TEXT_QUESTION:
                case RADIO_BUTTON_QUESTION:
                    String answer = question.getQuestionAnswer();
                    if (answer == null || answer.isEmpty()) {
                        return false;
                    }
                    break;

                default:
                    break;
            }
        }
        return true;
    }

    /**
     * Retrieves the answer from the view based on the type of question.
     *
     * @param type The type of the question (e.g., RADIO_BUTTON_QUESTION, TEXT_QUESTION, CHECK_BOX_QUESTION).
     * @param view The view from which to retrieve the answer.
     * @return The answer as a String, or an empty String if the question type is unknown.
     */

    private static String getHeroQuestionAnswers(String type, View view) {
        Log.d("QuestionType", type);
        switch (type) {
            case RADIO_BUTTON_QUESTION:
                return SurveyUtils.getSelectedRadioButtonAnswer(view);

            case TEXT_QUESTION:
                return SurveyUtils.getTextInputAnswer(view);

            case CHECK_BOX_QUESTION:
                return SurveyUtils.getSelectedCheckBoxAnswer(view).toString();

            default:
                Log.d("UnknownQuestionType", "Unrecognized question type: " + type);
                return "";
        }
    }


    /**
     * Builds the JSON payload persisted for a survey draft.
     * Captures the per-question answers currently held by the in-memory question models, plus the
     * restore phase, the server update path (for the remaining-questions resubmission), and the
     * external-survey pending state.
     *
     * @param phase           "hero" (restore inline view) or "remaining" (restore bottom sheet only).
     * @param updatePath      The server response id used to resubmit remaining answers, or null.
     * @param externalPending The {@code EXTERNAL_SURVEY_*} value, or 0 when there is no external survey.
     * @param questions       The survey question models to read answers from.
     * @return The serialized draft JSON, or null if it could not be built.
     */
    public static String buildDraftJson(String phase, String updatePath, int externalPending, List<StudyResponse.Surveys.Questions> questions) {
        try {
            JSONArray answers = new JSONArray();
            if (questions != null) {
                for (StudyResponse.Surveys.Questions question : questions) {
                    String type = question.getContent().getType();
                    // Label and external-survey questions carry no answer to restore.
                    if (LABEL.equals(type) || EXTERNAL_SURVEY.equals(type)) {
                        continue;
                    }

                    JSONObject answerObject = new JSONObject();
                    boolean hasAnswer = false;

                    if (CHECK_BOX_QUESTION.equals(type)) {
                        List<String> multipleAnswer = question.getMultipleAnswer();
                        if (multipleAnswer != null && !multipleAnswer.isEmpty()) {
                            JSONArray multipleAnswerArray = new JSONArray();
                            for (String option : multipleAnswer) {
                                multipleAnswerArray.put(option);
                            }
                            answerObject.put("multiple_answer", multipleAnswerArray);
                            hasAnswer = true;
                        }
                    } else {
                        String answer = question.getQuestionAnswer();
                        if (answer != null && !answer.isEmpty()) {
                            answerObject.put("answer", answer);
                            hasAnswer = true;
                        }
                    }

                    if (!hasAnswer) {
                        continue;
                    }

                    answerObject.put("question_id", question.getId());
                    answerObject.put("type", type);
                    answers.put(answerObject);
                }
            }

            JSONObject root = new JSONObject();
            root.put("phase", phase);
            if (updatePath != null) {
                root.put("update_path", updatePath);
            }
            root.put("external_pending", externalPending);
            root.put("answers", answers);
            return root.toString();
        } catch (JSONException e) {
            Log.e("SurveyDraft", "Failed to build draft JSON: " + e.getMessage());
            return null;
        }
    }

    /**
     * Restores a saved draft JSON into the provided question models (matching by question id) and
     * returns the restore metadata (phase, update path, external state).
     *
     * @param json      The persisted draft JSON.
     * @param questions The current question models to populate with the saved answers.
     * @return The parsed {@link SurveyDraft}, or null if the JSON could not be parsed.
     */
    public static SurveyDraft restoreDraftIntoQuestions(String json, List<StudyResponse.Surveys.Questions> questions) {
        if (json == null) {
            return null;
        }
        try {
            JSONObject root = new JSONObject(json);
            String phase = root.optString("phase", "hero");
            String updatePath = root.has("update_path") ? root.optString("update_path") : null;
            int externalPending = root.optInt("external_pending", DEFAULT_SURVEY);

            JSONArray answers = root.optJSONArray("answers");
            if (answers != null && questions != null) {
                for (int i = 0; i < answers.length(); i++) {
                    JSONObject answerObject = answers.optJSONObject(i);
                    if (answerObject == null) {
                        continue;
                    }
                    int questionId = answerObject.optInt("question_id", -1);
                    StudyResponse.Surveys.Questions question = findQuestionById(questions, questionId);
                    if (question == null) {
                        continue;
                    }
                    if (answerObject.has("multiple_answer")) {
                        JSONArray multipleAnswerArray = answerObject.optJSONArray("multiple_answer");
                        List<String> multipleAnswer = new ArrayList<>();
                        if (multipleAnswerArray != null) {
                            for (int j = 0; j < multipleAnswerArray.length(); j++) {
                                multipleAnswer.add(multipleAnswerArray.optString(j));
                            }
                        }
                        question.setMultipleAnswer(multipleAnswer);
                    } else if (answerObject.has("answer")) {
                        question.setQuestionAnswer(answerObject.optString("answer"));
                    }
                }
            }

            return new SurveyDraft(phase, updatePath, externalPending);
        } catch (JSONException e) {
            Log.e("SurveyDraft", "Failed to restore draft: " + e.getMessage());
            return null;
        }
    }

    /**
     * Finds a question in the list by its id.
     *
     * @param questions  The list of questions to search.
     * @param questionId The id to match.
     * @return The matching question, or null if none is found.
     */
    private static StudyResponse.Surveys.Questions findQuestionById(List<StudyResponse.Surveys.Questions> questions, int questionId) {
        for (StudyResponse.Surveys.Questions question : questions) {
            Integer id = question.getId();
            if (id != null && id == questionId) {
                return question;
            }
        }
        return null;
    }

    /**
     * Checks if the current survey for the user has an external survey.
     *
     * @return 0 if it's a default survey.
     * 1 if there is an external survey without a hero question.
     * 2 if there is an external survey with a hero question.
     */
    public static Integer checkExternalSurvey(List<StudyResponse.Surveys.Questions> questionsList) {
        if (questionsList.size() == 1) {
            if (questionsList.get(0).getContent().getType().equals(EXTERNAL_SURVEY)) return 1;
        } else if (questionsList.size() >= 2) {
            if (questionsList.get(1).getContent().getType().equals(EXTERNAL_SURVEY)) {
                return 2;
            }
        }
        return 0;
    }

    public static Boolean shouldShowSurveyView(Context context, boolean isVisibleOnStops) {
        // User will receive a survey every `surveyLaunchCount` app launches
        if (Application.get().getAppLaunchCount() % launchesUntilSurveyShown != 0) return false;

        // Don't show the UI if there's a reminder date that is still in the future.
        Date reminderDate = getSurveyRequestReminderDate(context);
        if (reminderDate != null && reminderDate.after(new Date())) {
            return false;
        }

        // If the survey view is not visible on stops, perform additional checks
        if (!isVisibleOnStops) {
            DonationsManager donationsManager = Application.getDonationsManager();
            // If the donation UI is visible, do not show the survey on the map
            // Otherwise, show the survey on the map
            return !donationsManager.shouldShowDonationUI();
        }

        return true;
    }

    public static void remindUserLater(Context context) {
        // Calculate the delay in milliseconds:
        // 86400 seconds in a day * remindMeLaterDays * 1000 milliseconds per second
        long dateInMilliSeconds = 86400L * remindMeLaterDays * 1000;

        // Future date when the reminder should be triggered
        Date futureDate = new Date((new Date()).getTime() + dateInMilliSeconds);

        // Save the calculated future date in SharedPreferences as the survey reminder date
        SurveyPreferences.setSurveyReminderDate(context, futureDate);
    }

    /**
     * @return Optional date at which the app should remind the user to take survey.
     */
    private static Date getSurveyRequestReminderDate(Context context) {
        long timestamp = SurveyPreferences.getSurveyReminderDate(context);
        if (timestamp < 1) {
            return null;
        }

        return new Date(timestamp);
    }

    public static Boolean checkValidResponse(StudyResponse studyResponse) {
        return studyResponse != null && studyResponse.getSurveys() != null && !studyResponse.getSurveys().isEmpty();
    }

    public static Boolean isSurveyValid(StudyResponse.Surveys survey) {
        return survey != null && survey.getStudy() != null;
    }

    public static boolean isValidEmbeddedDataList(ArrayList<String> embeddedDataList) {
        return embeddedDataList != null && !embeddedDataList.isEmpty();
    }

    /**
     * Converts an array of route IDs to an ArrayList.
     *
     * @param routes An array of route IDs.
     * @return An ArrayList containing the route IDs from the input array.
     */
    public static ArrayList<String> getRoutesIDList(String[] routes) {
        return new ArrayList<>(Arrays.asList(routes));
    }

    /**
     * Returns the stop identifier if the stop is non-null, has a valid ID,
     * and is marked as visible; otherwise, returns null.
     *
     * @param currentStop    The current stop object.
     * @param visibleOnStops Indicates if the stop is visible.
     * @return The stop identifier or null if conditions are not met.
     */
    public static String getCurrentStopIdentifier(ObaStop currentStop, boolean visibleOnStops) {
        return (currentStop != null && currentStop.getId() != null && visibleOnStops) ? currentStop.getId() : null;
    }

    /**
     * Returns the current stop latitude if the stop is non-null and visible.
     *
     * @param currentStop    The current stop object.
     * @param visibleOnStops Indicates if the stop is visible.
     * @return The current stop latitude or 0 if the stop is null or not visible.
     */

    public static double getCurrentStopLatitude(ObaStop currentStop, boolean visibleOnStops) {
        if (currentStop == null || !visibleOnStops) return 0;
        return currentStop.getLatitude();
    }

    /**
     * Returns the current stop longitude if the stop is non-null and visible.
     *
     * @param currentStop    The current stop object.
     * @param visibleOnStops Indicates if the stop is visible.
     * @return The current stop longitude or 0 if the stop is null or not visible.
     */

    public static double getCurrentStopLongitude(ObaStop currentStop, boolean visibleOnStops) {
        if (currentStop == null || !visibleOnStops) return 0;
        return currentStop.getLongitude();
    }
}
