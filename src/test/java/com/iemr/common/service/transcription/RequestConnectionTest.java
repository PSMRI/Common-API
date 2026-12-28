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

import static org.assertj.core.api.Assertions.assertThat;

import org.apache.tomcat.jdbc.pool.DataSource;
import org.apache.tomcat.jdbc.pool.PoolProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.iemr.common.data.transcription.TranscriptionLog;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;

/** A request with an open session (open-in-view), on a real connection pool. */
class RequestConnectionTest {

	private DataSource pool;
	private LocalContainerEntityManagerFactoryBean factoryBean;
	private EntityManagerFactory factory;
	private EntityManager requestSession;
	private RequestConnection requestConnection;

	@BeforeEach
	void openRequest() {
		PoolProperties settings = new PoolProperties();
		settings.setDriverClassName("org.h2.Driver");
		settings.setUrl("jdbc:h2:mem:dictation;DB_CLOSE_DELAY=-1");
		settings.setTestOnBorrow(true);
		settings.setValidationQuery("SELECT 1");
		pool = new DataSource(settings);
		HibernateJpaVendorAdapter hibernate = new HibernateJpaVendorAdapter();
		hibernate.setGenerateDdl(true);
		factoryBean = new LocalContainerEntityManagerFactoryBean();
		factoryBean.setDataSource(pool);
		factoryBean.setJpaVendorAdapter(hibernate);
		factoryBean.setPackagesToScan("com.iemr.common.data.transcription");
		factoryBean.afterPropertiesSet();
		factory = factoryBean.getObject();
		DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
		beans.registerSingleton("entityManagerFactory", factory);
		requestConnection = new RequestConnection(beans.getBeanProvider(EntityManagerFactory.class));
		requestSession = factory.createEntityManager();
		TransactionSynchronizationManager.bindResource(factory, new EntityManagerHolder(requestSession));
	}

	@AfterEach
	void closeRequest() {
		TransactionSynchronizationManager.unbindResourceIfPossible(factory);
		requestSession.close();
		factoryBean.destroy();
		pool.close();
	}

	private TranscriptionLog save(TranscriptionLog row) {
		return new TransactionTemplate(new JpaTransactionManager(factory))
				.execute(status -> SharedEntityManagerCreator.createSharedEntityManager(factory).merge(row));
	}

	@Test
	void theConnectionIsFreeDuringTheCallAndTheRowIsStillFinished() throws Exception {
		TranscriptionLog row = new TranscriptionLog();
		row.setStatus("STARTED");
		row = save(row);
		assertThat(pool.getActive()).as("the request keeps its connection").isEqualTo(1);

		requestConnection.release();

		assertThat(pool.getActive()).as("during the call").isZero();
		row.setStatus("SUCCESS");
		row.setLatencyMs(22_520);
		save(row);
		try (var connection = pool.getConnection();
				var rows = connection.createStatement()
						.executeQuery("SELECT Status, LatencyMs FROM t_transcription_log")) {
			assertThat(rows.next()).isTrue();
			assertThat(rows.getString(1)).isEqualTo("SUCCESS");
			assertThat(rows.getInt(2)).isEqualTo(22_520);
			assertThat(rows.next()).as("one row only").isFalse();
		}
	}

	@Test
	void doesNothingWithoutAnOpenSession() {
		TransactionSynchronizationManager.unbindResource(factory);

		requestConnection.release();

		assertThat(pool.getActive()).isZero();
	}
}
