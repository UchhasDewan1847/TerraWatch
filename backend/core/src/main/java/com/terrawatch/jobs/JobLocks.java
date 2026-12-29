package com.terrawatch.jobs;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Set;

import javax.sql.DataSource;

import jakarta.annotation.PreDestroy;

import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.listener.JobExecutionListener;
import org.springframework.stereotype.Component;

/**
 * Shows the other copies of this service which jobs are really running. Each copy keeps
 * one database connection open and holds a lock for each of its jobs on it. If the copy
 * crashes, the connection closes and PostgreSQL releases its locks by itself.
 */
@Component
class JobLocks implements JobExecutionListener {

	/** Keeps our lock numbers apart from those of others, such as Flyway. */
	private static final int NAMESPACE = 7_301;

	private final DataSource dataSource;

	private final Set<Long> mine = new HashSet<>();

	private Connection connection;

	JobLocks(DataSource dataSource) {
		this.dataSource = dataSource;
	}

	@Override
	public synchronized void beforeJob(JobExecution execution) {
		this.mine.add(execution.getId());
		call("select pg_try_advisory_lock(?, ?)", execution.getId());
	}

	@Override
	public synchronized void afterJob(JobExecution execution) {
		if (this.mine.remove(execution.getId())) {
			call("select pg_advisory_unlock(?, ?)", execution.getId());
		}
	}

	/** Whether no copy is working on this run any more. */
	synchronized boolean isAbandoned(long runId) {
		if (this.mine.contains(runId) || !call("select pg_try_advisory_lock(?, ?)", runId)) {
			return false;
		}
		call("select pg_advisory_unlock(?, ?)", runId);
		return true;
	}

	private boolean call(String sql, long runId) {
		try {
			return call(connection(), sql, runId);
		}
		catch (SQLException ex) {
			throw new IllegalStateException("Cannot use the lock of job run " + runId, ex);
		}
	}

	Connection connection() throws SQLException {
		if (this.connection == null || !this.connection.isValid(1)) {
			close();
			this.connection = this.dataSource.getConnection();
			for (long runId : this.mine) {
				call(this.connection, "select pg_try_advisory_lock(?, ?)", runId);
			}
		}
		return this.connection;
	}

	private static boolean call(Connection connection, String sql, long runId) throws SQLException {
		try (PreparedStatement statement = connection.prepareStatement(sql)) {
			statement.setInt(1, NAMESPACE);
			statement.setInt(2, (int) runId);
			try (ResultSet result = statement.executeQuery()) {
				return result.next() && result.getBoolean(1);
			}
		}
	}

	@PreDestroy
	synchronized void close() throws SQLException {
		if (this.connection != null) {
			this.connection.close();
			this.connection = null;
		}
	}

}
