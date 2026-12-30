/*******************************************************************************
 * Copyright (c) 2027 IBM Corporation and others.
 *
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *     IBM Corporation - initial API and implementation
 *******************************************************************************/
package org.eclipse.jdt.internal.debug.ui.actions;

import org.eclipse.jdt.internal.debug.ui.IJDIPreferencesConstants;

/**
 * Enable/disable showing the carrier thread as a child of the virtual thread mounted on it, and labelling it as a carrier thread.
 */
public class ShowCarrierThreadsAction extends ToggleBooleanPreferenceAction {

	@Override
	protected String getPreferenceKey() {
		return IJDIPreferencesConstants.PREF_SHOW_CARRIER_THREADS;
	}

	@Override
	protected String getCompositeKey() {
		return getPreferenceKey();
	}

}
