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
package com.iemr.common.model.institute;

import com.iemr.common.model.user.SubDirectoryModel;
import com.iemr.common.model.userbeneficiary.DirectoryModel;

import lombok.Data;

public @Data class InstituteDirectoryMapping
{
	private Long instituteDirMapID;
	private Integer institutionID;
	private InstituteModel institute;
	private Integer instituteDirectoryID;
	private DirectoryModel directory;
	private Integer instituteSubDirectoryID;
	private SubDirectoryModel subDirectory;
	private Integer instituteRouteDirectoryID;
	private Boolean deleted;
	// private String createdBy;
	// private Timestamp createdDate;
	// private String modifiedBy;
	// private Timestamp lastModDate;
}
