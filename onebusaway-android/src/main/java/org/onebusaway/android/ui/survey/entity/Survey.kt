package org.onebusaway.android.ui.survey.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * Entity class representing a Survey, linked to a Study via a foreign key, with fields for ID, study ID, name, and state.
 */
@Entity(
    tableName = "surveys", foreignKeys = [ForeignKey(
        entity = Study::class,
        parentColumns = ["study_id"],
        childColumns = ["study_id"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class Survey(
    @PrimaryKey val survey_id: Int,
    val study_id: Int,
    val name: String,
    val state: Int,
    /** JSON holding the hero-question answer when state == SURVEY_DRAFT */
    val draft_answers: String? = null,
    /** JSON holding bottom-sheet question answers when state == SURVEY_DRAFT */
    val draft_bottom_sheet_answers: String? = null,
    /** Server-side submission path for remaining questions, saved with draft */
    val update_survey_path: String? = null
)
