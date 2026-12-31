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
package com.iemr.common.repository.feedback;

import java.util.ArrayList;
import java.util.Objects;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.stereotype.Repository;

import com.iemr.common.data.users.EmailStatus;

@Repository
public interface EmailStatusRepository extends CrudRepository<EmailStatus, Long>
{

	@Query("select emailStatusID, emailStatus, emailStatusDesc from EmailStatus where deleted=false "
			+ "order by emailStatus asc")
	public ArrayList<Object[]> findAllEmailStatus();

	@Query("select emailStatusID from EmailStatus where deleted=false and emailStatus='New' "
			+ "order by emailStatus asc")
	public Integer findNewEmailStatusID();
}
