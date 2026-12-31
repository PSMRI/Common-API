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
package com.iemr.common.service.mctshistory;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.iemr.common.data.mctshistory.MctsCallResponseDetail;
import com.iemr.common.data.mctshistory.MctsOutboundCallDetail;
import com.iemr.common.repository.mctshistory.OutboundHistoryRepository;
import com.iemr.common.repository.mctshistory.OutboundResponseRepository;
import com.iemr.common.utils.exception.IEMRException;
import com.iemr.common.utils.mapper.InputMapper;

@Service
public class OutboundHistoryServiceImpl implements OutboundHistoryService {

	private OutboundHistoryRepository outboundHistoryRepository;

	/**
	 * @param outboundHistoryRepository the outboundHistoryRepository to set
	 */
	@Autowired
	public void setOutboundHistoryRepository(OutboundHistoryRepository outboundHistoryRepository) {
		this.outboundHistoryRepository = outboundHistoryRepository;
	}

	private OutboundResponseRepository outboundResponseRepository;
	/**
	 * @param outboundResponseRepository the outboundResponseRepository to set
	 */
	@Autowired
	public void setOutboundResponseRepository(OutboundResponseRepository outboundResponseRepository) {
		this.outboundResponseRepository = outboundResponseRepository;
	}
	
	private InputMapper inputMapper = new InputMapper();
	
	/*
	 * (non-Javadoc)
	 * 
	 * @see
	 * com.iemr.mcts.services.agent.MctsOutboundCallDeatilService#getCallHistory
	 * (java.lang.String)
	 */
	@Override
	public String getCallHistory(String request) throws IEMRException, JsonMappingException, JsonProcessingException {
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
		List<MctsOutboundCallDetail> mctsOutboundCallDetails = new ArrayList<MctsOutboundCallDetail>();
		
		MctsOutboundCallDetail callDetail = objectMapper.readValue(request, MctsOutboundCallDetail.class);

			mctsOutboundCallDetails = outboundHistoryRepository.getCallHistory(callDetail.getBeneficiaryRegID());
		return mctsOutboundCallDetails.toString();
	}
	
	@Override
	public String getMctsCallResponse(String request) throws IEMRException, JsonMappingException, JsonProcessingException {
		ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
		MctsOutboundCallDetail callDetail = objectMapper.readValue(request, MctsOutboundCallDetail.class);
		List<MctsCallResponseDetail> callResponseDetails = new ArrayList<MctsCallResponseDetail>();
		callResponseDetails = outboundResponseRepository.getMctsCallResponse(callDetail.getCallDetailID());
		return callResponseDetails.toString();
	}


}
