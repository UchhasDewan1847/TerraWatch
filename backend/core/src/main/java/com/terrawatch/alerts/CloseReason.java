package com.terrawatch.alerts;

enum CloseReason {

	/** The risk ended and someone had confirmed the alert. */
	CONFIRMED,
	/** The risk ended and nobody ever confirmed. This is what safety reports look for. */
	UNCONFIRMED,
	/** A newer forecast no longer expects the risk. */
	RISK_PASSED,
	SITE_DELETED

}
