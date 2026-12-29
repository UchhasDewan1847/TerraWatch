package com.terrawatch.audit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Records in the audit log that a user completed this method. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Audited {

	String action();

	/** An expression for the affected id, such as "#id" or "#result.id()". */
	String target();

}
