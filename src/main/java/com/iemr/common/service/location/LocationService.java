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
package com.iemr.common.service.location;


import java.util.List;

import com.iemr.common.data.location.CityDetails;
import com.iemr.common.data.location.Country;
import com.iemr.common.data.location.DistrictBlock;
import com.iemr.common.data.location.DistrictBranchMapping;
import com.iemr.common.data.location.Districts;
import com.iemr.common.data.location.States;

public interface LocationService {

	public List<States> getStates(int id);

	public List<Districts> getDistricts(int id);
	
	public List<Districts> findStateDistrictBy(int id);

	public List<DistrictBlock> getDistrictBlocks(int id);

	public abstract List<CityDetails> getCities(int id);

	public abstract List<DistrictBranchMapping> getDistrilctBranchs(int id);

	public List<Country> getCountries();
	
	//public Iterable<States> getDisricts();
	
	//public Iterable<States> getTalukas();
	
	//public Iterable<States> getVillages();
}
