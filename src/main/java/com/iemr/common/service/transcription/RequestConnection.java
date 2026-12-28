/*
 * AMRIT – Accessible Medical Records via Integrated Technology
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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see https://www.gnu.org/licenses/.
 */
package com.iemr.common.service.transcription;

import org.hibernate.engine.spi.SessionImplementor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import jakarta.persistence.EntityManagerFactory;

/**
 * Gives the request's database connection back to the pool before a long call to another server. Otherwise the
 * request keeps its connection from its first query to its end (open-in-view), so a few slow dictations could use up
 * the pool, and the idle connection may be dead when the answer arrives. The next query takes a new connection.
 */
@Component
public class RequestConnection {

	private final Logger logger = LoggerFactory.getLogger(RequestConnection.class);

	private final ObjectProvider<EntityManagerFactory> entityManagerFactory;

	public RequestConnection(ObjectProvider<EntityManagerFactory> entityManagerFactory) {
		this.entityManagerFactory = entityManagerFactory;
	}

	void release() {
		EntityManagerFactory factory = entityManagerFactory.getIfAvailable();
		if (factory == null || TransactionSynchronizationManager.isActualTransactionActive()) {
			return;
		}
		try {
			if (TransactionSynchronizationManager.getResource(factory) instanceof EntityManagerHolder holder) {
				holder.getEntityManager().unwrap(SessionImplementor.class).getJdbcCoordinator().getLogicalConnection()
						.manualDisconnect();
			}
		} catch (RuntimeException e) {
			// Only an optimisation: the dictation goes on with the connection it has.
			logger.warn("The database connection could not be released early: {}", e.getClass().getSimpleName());
		}
	}
}
