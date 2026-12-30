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
package com.iemr.common.model.reports;

import java.sql.Timestamp;

import com.google.gson.GsonBuilder;
import com.google.gson.LongSerializationPolicy;

import lombok.Data;
@Data
public class CallSummaryReport {

	private Long SNo;
	private Timestamp dateOfCall;
	private String callerPhoneNumber;
	private String agentID;
	private String agentName;
	private String skillSet;
	private String callType;
	private String callSubType;
	private Integer providerServiceMapID;
	private String closureRemark;
	
	@Override
	public String toString() {

		return new GsonBuilder().setLongSerializationPolicy(LongSerializationPolicy.STRING).serializeNulls()
				.setDateFormat("dd-MM-yyyy HH:mm:ss").create().toJson(this);

	}
	
	public CallSummaryReport(Long SNo, Timestamp dateOfCall, String callerPhoneNumber,String agentID, String firstName,
			String receivedRoleName,String callTypeName, String callSubTypeName, Integer providerServiceMapID, String remarks) {
		this.SNo=SNo;
		this.dateOfCall=dateOfCall;
		this.callerPhoneNumber=callerPhoneNumber;
		this.agentID=agentID;
		this.agentName=firstName;
		this.skillSet=receivedRoleName;
		this.callType=callTypeName;
		this.callSubType=callSubTypeName;
		this.providerServiceMapID=providerServiceMapID;
		this.closureRemark=remarks;
	}
}
