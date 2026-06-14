package org.onebusaway.android.ui.survey.repository

import android.content.Context
import androidx.room.Room
import org.onebusaway.android.database.AppDatabase
import org.onebusaway.android.database.MIGRATION_1_2
import org.onebusaway.android.database.MIGRATION_2_3
import org.onebusaway.android.ui.survey.entity.Study
import org.onebusaway.android.ui.survey.entity.Survey

/**
 * Repository class for managing Study and Survey data operations.
 * Provides methods for interacting with Study and Survey entities.
 */

class SurveyRepository(context: Context) {
    private val db: AppDatabase = Room.databaseBuilder(
        context.applicationContext, AppDatabase::class.java, "study-survey-db"
    ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()

    private val studiesDao = db.studiesDao()
    private val surveysDao = db.surveysDao()

    suspend fun addOrUpdateStudy(study: Study) {
        val existingStudy = studiesDao.getStudyById(study.study_id)
        if (existingStudy == null) {
            studiesDao.insertStudy(study)
        } else {
            studiesDao.updateStudy(study)
        }
    }

    suspend fun getAllStudies(): List<Study> {
        return studiesDao.getAllStudies()
    }

    suspend fun addSurvey(survey: Survey) {
        surveysDao.insertSurvey(survey)
    }

    suspend fun getSurveysForStudy(studyId: Int): List<Survey> {
        return surveysDao.getSurveysByStudyId(studyId)
    }

    suspend fun checkSurveyCompleted(surveyId: Int): Boolean {
        val survey = surveysDao.getSurveyById(surveyId)
        // Only terminal states (completed=1, skipped=2) count as "done".
        // Drafts (state=3) are in-progress and should NOT be filtered out.
        return survey != null && (survey.state == 1 || survey.state == 2)
    }

    suspend fun isSurveyDraft(surveyId: Int): Boolean {
        return surveysDao.isSurveyDraft(surveyId)
    }

    suspend fun getSurveyById(surveyId: Int): Survey? {
        return surveysDao.getSurveyById(surveyId)
    }

    suspend fun getAllSurveys(): List<Survey> {
        return surveysDao.getAllSurveys();
    }
}
