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

        // Survey has a restorable, in-progress draft (re-show and restore on the next eligible cycle).
        const val SURVEY_IN_PROGRESS = 3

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
            // Terminal states (completed/skipped) clear any saved draft via draft_state = null.
            val newSurvey = Survey(curSurvey.id, curSurvey.study.id, curSurvey.name, state, null)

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
         * Saves (or replaces) a survey draft, marking it as [SURVEY_IN_PROGRESS] so it is re-shown and
         * restored on the next eligible cycle.
         *
         * @param context
         * @param curSurvey The current survey whose draft is being saved.
         * @param draftJson JSON payload describing the restorable state (phase, answers, external state).
         */
        @JvmStatic
        fun saveSurveyDraft(context: Context, curSurvey: StudyResponse.Surveys, draftJson: String) {
            val surveyRepo = SurveyRepository(context)

            val newStudy = Study(
                curSurvey.study.id, curSurvey.study.name, curSurvey.study.description, true
            )
            val newSurvey = Survey(
                curSurvey.id, curSurvey.study.id, curSurvey.name, SURVEY_IN_PROGRESS, draftJson
            )

            coroutineScope.launch {
                try {
                    surveyRepo.addOrUpdateStudy(newStudy)
                    surveyRepo.addSurvey(newSurvey)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        /**
         * Marks an existing survey row as completed and clears its draft. Used by the external-survey
         * web view once the page has loaded (the "reached the external survey" boundary).
         *
         * @param context
         * @param surveyId The ID of the survey to mark completed.
         */
        @JvmStatic
        fun markSurveyCompletedById(context: Context, surveyId: Int) {
            val surveyRepo = SurveyRepository(context)
            coroutineScope.launch {
                try {
                    surveyRepo.markCompletedById(surveyId)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        /**
         * Returns the persisted state for a survey.
         *
         * @param context
         * @param surveyId The ID of the survey to check.
         * @return One of [SURVEY_COMPLETED], [SURVEY_SKIPPED], [SURVEY_IN_PROGRESS], or 0 when unseen.
         */
        @JvmStatic
        fun getSurveyState(context: Context, surveyId: Int): Int {
            val surveyRepo = SurveyRepository(context)
            return runBlocking {
                try {
                    surveyRepo.getSurveyState(surveyId) ?: 0
                } catch (e: Exception) {
                    e.printStackTrace()
                    0
                }
            }
        }

        /**
         * Returns the persisted survey row (including its draft payload) for the given ID, or null.
         *
         * @param context
         * @param surveyId The ID of the survey to load.
         */
        @JvmStatic
        fun getSurveyDraft(context: Context, surveyId: Int): Survey? {
            val surveyRepo = SurveyRepository(context)
            return runBlocking {
                try {
                    surveyRepo.getSurvey(surveyId)
                } catch (e: Exception) {
                    e.printStackTrace()
                    null
                }
            }
        }
    }
}
