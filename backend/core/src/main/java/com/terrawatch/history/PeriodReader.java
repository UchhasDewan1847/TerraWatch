package com.terrawatch.history;

import java.util.List;

import org.springframework.batch.infrastructure.item.support.AbstractItemCountingItemStreamItemReader;

/**
 * Reads the years to load. The parent class saves how many were done after every commit,
 * so a restarted job continues with the next year.
 */
class PeriodReader extends AbstractItemCountingItemStreamItemReader<Period> {

	private final List<Period> years;

	private int next;

	PeriodReader(Period whole) {
		this.years = whole.byYear();
		setName("periods");
	}

	@Override
	protected void doOpen() {
		this.next = 0;
	}

	@Override
	protected Period doRead() {
		return (this.next < this.years.size()) ? this.years.get(this.next++) : null;
	}

	@Override
	protected void jumpToItem(int index) {
		this.next = index;
	}

	@Override
	protected void doClose() {
	}

}
