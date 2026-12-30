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
package com.iemr.common.data.brd;

import java.math.BigInteger;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;


import lombok.Data;

@Data
@JsonInclude(Include.ALWAYS)
public class BRDIntegrationData {
	
	private Timestamp dateTime;
	private BigInteger beneficiaryId;
	private BigInteger beneficiaryRegId;
	private BigInteger bencallId;
	private String receivedRoleName;
	private String gender;
	private Integer age;
	private String martialStatus;
	private String state;
	private String district;
	private String block;
	private String village;
	//private String address;
	private String pincode;
	private String callGroupType;
	
	private String callType;
	
	private BigInteger prescriptionId;
	private String drugName;
	private String diseasesummary;
	private String selectedDiagnosis;
	private String categoryName;
	private String subCategoryName;
	
	public static List<BRDIntegrationData> getBRDDetails(ArrayList<Object[]> obj) {
		List<BRDIntegrationData> list = new ArrayList<BRDIntegrationData>();
		if (obj != null && obj.size() > 0) {
			for (Object[] obj1 : obj) {
				BRDIntegrationData tmpOBJ = new BRDIntegrationData((Timestamp) obj1[0], (BigInteger) obj1[1],
						(BigInteger) obj1[2], (BigInteger) obj1[3], (String) obj1[4], (String) obj1[5],
						(Integer) obj1[6], (String) obj1[7], (String) obj1[8], (String) obj1[9], (String) obj1[10],
						(String) obj1[11], (String) obj1[12], (String) obj1[13], (String) obj1[14],(BigInteger) obj1[15],
						(String) obj1[16], (String) obj1[17], (String) obj1[18], (String) obj1[19],(String) obj1[20]);
				list.add(tmpOBJ);
			}
		} else {
			return null;
		}
		return list;
	}

	public BRDIntegrationData(Timestamp dateTime, BigInteger beneficiaryId, BigInteger beneficiaryRegId,
			BigInteger bencallId, String receivedRoleName, String gender, Integer age, String martialStatus,
			String state, String district, String block, String village,
			/* String address, */ String pincode,
			String callGroupType, String callType,
			BigInteger prescriptionId, String drugName,String diseasesummary, String selectedDiagnosis, String categoryName,String subCategoryName) {
		super();
	
		this.dateTime = dateTime;
		this.beneficiaryId = beneficiaryId;
		this.beneficiaryRegId = beneficiaryRegId;
		this.bencallId = bencallId;
		this.receivedRoleName = receivedRoleName;
		this.gender = gender;
		this.age = age;
		this.martialStatus = martialStatus;
		this.state = state;
		this.district = district;
		this.block = block;
		this.village = village;
		//this.address = address;
		this.pincode = pincode;
		this.callGroupType = callGroupType;
		this.callType = callType;
		
		this.prescriptionId = prescriptionId;
		this.drugName = drugName;
		this.diseasesummary = diseasesummary;
		this.selectedDiagnosis = selectedDiagnosis;
		this.categoryName = categoryName;
		this.subCategoryName = subCategoryName;
	}
	
	


}
