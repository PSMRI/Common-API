/*
* AMRIT – Accessible Medical Records via Integrated Technologies 
* Integrated EHR (Electronic Health Records) Solution 
*
* Copyright (C) "Piramal Swasthya Management and Research Institute" 
*
* This file is part of AMRIT.
*
* This program is free software: you can redistribute it and/or modify
* it under the terms of the GNU General Public License as published by
* the Free Software Foundation, either version 3 of the License, or
* (at your option) any later version.
*
* This program is distributed in the hope that it will be useful,
* but WITHOUT ANY WARRANTY; without even the implied warranty of
* MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
* GNU General Public License for more details.
*
* You should have received a copy of the GNU General Public License
* along with this program.  If not, see https://www.gnu.org/licenses/.
*/
package com.iemr.common.data.questionconfig;

import java.sql.Timestamp;

import com.google.gson.annotations.Expose;
import com.iemr.common.utils.mapper.OutputMapper;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.Data;

/**
 * 
 * @author WA875423
 *
 */
@Entity
@Table(name = "m_Questionnaire")
@Data
public class QuestionnaireDetail {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Expose
	@Column(name = "QuestionID")
	private Long questionID;

	@Expose
	@Column(name = "Question")
	private String question;

	@Expose
	@Column(name = "QuestionDesc")
	private String questionDesc;

	@OneToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "questionTypeID", insertable = false, updatable = false)
	@Expose
	private QuestionTypeDetail questionTypeDetail;

	@Expose
	@Column(name = "AnswerType")
	private String answerType;

	@Expose
	@Column(name = "TriggerFeedback")
	private Boolean triggerFeedback;

	@Expose
	@Column(name = "TriggerFeedbackFor")
	private String triggerFeedbackFor;

	@Column(name = "ProviderServiceMapID")
	@Expose
	private Integer providerServiceMapID;

	@Column(name = "Deleted", insertable = false, updatable = true)
	@Expose
	private Boolean deleted;

	@Column(name = "CreatedBy")
	@Expose
	private String createdBy;

	@Column(name = "CreatedDate", insertable = false, updatable = false)
	private Timestamp createdDate;

	@Column(name = "ModifiedBy")
	private Boolean modifiedBy;

	@Column(name = "LastModDate", insertable = false, updatable = false)
	private Timestamp lastModDate;

	/**
	 * Default Constructor
	 */
	public QuestionnaireDetail() {
	}

	/**
	 * constructor with parameters
	 */
	public QuestionnaireDetail(Long questionID, String question, String questionDesc) {

		this.questionID = questionID;
		this.question = question;
		this.questionDesc = questionDesc;
	}

	@Transient
	private OutputMapper outputMapper = new OutputMapper();

	/*
	 * (non-Javadoc)
	 * 
	 * @see java.lang.Object#toString()
	 */
	@Override
	public String toString() {

		return outputMapper.gson().toJson(this);
	}

}
