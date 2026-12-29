package com.terrawatch.alerts;

enum AlertState {

	/** Nobody has been told, because the site has no contacts. */
	OPEN,
	/** The first contact has been told. */
	NOTIFIED,
	/** Nobody responded in time, so another contact was told. */
	ESCALATED,
	/** Someone confirmed that they have seen it. */
	ACKNOWLEDGED,
	CLOSED

}
