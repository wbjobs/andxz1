package org.onebusaway.android.ui.survey.utils

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.onebusaway.android.io.request.survey.model.StudyResponse
import org.onebusaway.android.ui.survey.entity.Study
import org.onebusaway.android.ui.survey.entity.Survey
import org.onebusaway.android.ui.survey.repository.SurveyRepository

/**
 * Utility class for handling operations related to surveys in the database.
 */
class SurveyDbHelper {

    companion object {
        // Coroutine scope for performing background operations.
        private val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

        // Constants representing survey states.
        const val SURVEY_COMPLETED = 1
        const val SURVEY_SKIPPED = 2
        const val SURVEY_DRAFT = 3

        /**
         * Marks a survey as completed or skipped and updates the database.
         *
         * @param context
         * @param curSurvey The current survey data to be updated.
         * @param state The state of the survey (e.g., completed or skipped).
         */
        @JvmStatic
        fun markSurveyAsCompletedOrSkipped(context: Context, curSurvey: StudyResponse.Surveys, state: Int) {
            val surveyRepo = SurveyRepository(context)

            val newStudy = Study(
                curSurvey.study.id, curSurvey.study.name, curSurvey.study.description, true
            )
            val newSurvey = Survey(curSurvey.id, curSurvey.study.id, curSurvey.name, state)

            coroutineScope.launch {
                try {
                    surveyRepo.addOrUpdateStudy(newStudy)
                    surveyRepo.addSurvey(newSurvey)
                    Log.d("All Saved Surveys", surveyRepo.getAllSurveys().toString())
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        /**
         * Checks if a survey has been completed or skipped (terminal states 1 or 2).
         * Drafts (state 3) are NOT considered completed.
         *
         * @param context
         * @param surveyId The ID of the survey to check.
         * @return True if the survey is in a terminal state, false otherwise.
         */
        @JvmStatic
        fun isSurveyCompleted(context: Context, surveyId: Int): Boolean {
            val surveyRepo = SurveyRepository(context)
            return runBlocking {
                try {
                    surveyRepo.checkSurveyCompleted(surveyId)
                } catch (e: Exception) {
                    e.printStackTrace()
                    false
                }
            }
        }

        /**
         * Checks if a survey is in draft state (state == 3).
         *
         * @param context
         * @param surveyId The ID of the survey to check.
         * @return True if the survey is a draft, false otherwise.
         */
        @JvmStatic
        fun isSurveyDraft(context: Context, surveyId: Int): Boolean {
            val surveyRepo = SurveyRepository(context)
            return runBlocking {
                try {
                    surveyRepo.isSurveyDraft(surveyId)
                } catch (e: Exception) {
                    e.printStackTrace()
                    false
                }
            }
        }

        /**
         * Retrieves a survey row only if it is in draft state.
         *
         * @param context
         * @param surveyId The ID of the survey to retrieve.
         * @return The Survey entity if it exists and state == SURVEY_DRAFT, null otherwise.
         */
        @JvmStatic
        fun getSurveyDraft(context: Context, surveyId: Int): Survey? {
            val surveyRepo = SurveyRepository(context)
            return runBlocking {
                try {
                    val survey = surveyRepo.getSurveyById(surveyId)
                    if (survey != null && survey.state == SURVEY_DRAFT) survey else null
                } catch (e: Exception) {
                    e.printStackTrace()
                    null
                }
            }
        }

        /**
         * Saves a survey as a draft with the user's in-progress answers.
         *
         * @param context
         * @param curSurvey The current survey from the server response.
         * @param draftAnswers JSON string holding the hero-question answer.
         * @param bottomSheetAnswers JSON string holding bottom-sheet question answers.
         * @param updatePath Server-side submission path for remaining questions.
         */
        @JvmStatic
        fun saveDraftSurvey(
            context: Context,
            curSurvey: StudyResponse.Surveys,
            draftAnswers: String?,
            bottomSheetAnswers: String?,
            updatePath: String?
        ) {
            val surveyRepo = SurveyRepository(context)

            val newStudy = Study(
                curSurvey.study.id, curSurvey.study.name, curSurvey.study.description, true
            )
            val newSurvey = Survey(
                survey_id = curSurvey.id,
                study_id = curSurvey.study.id,
                name = curSurvey.name,
                state = SURVEY_DRAFT,
                draft_answers = draftAnswers,
                draft_bottom_sheet_answers = bottomSheetAnswers,
                update_survey_path = updatePath
            )

            coroutineScope.launch {
                try {
                    surveyRepo.addOrUpdateStudy(newStudy)
                    surveyRepo.addSurvey(newSurvey)
                    Log.d("DraftSurvey", "Draft saved for survey ${curSurvey.id}")
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }
}
