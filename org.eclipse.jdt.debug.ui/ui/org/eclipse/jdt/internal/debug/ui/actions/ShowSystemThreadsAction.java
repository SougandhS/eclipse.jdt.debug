/*******************************************************************************
 * Copyright (c) 2000, 2027 IBM Corporation and others.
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

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.eclipse.debug.core.DebugEvent;
import org.eclipse.debug.core.DebugException;
import org.eclipse.debug.core.model.IDebugTarget;
import org.eclipse.debug.core.model.IThread;
import org.eclipse.jdt.debug.core.IJavaThread;
import org.eclipse.jdt.debug.ui.IJavaDebugUIConstants;
import org.eclipse.jdt.internal.debug.core.model.JDIThread;
import org.eclipse.jdt.internal.debug.ui.JDIDebugUIPlugin;
import org.eclipse.jdt.internal.debug.ui.monitors.JavaElementContentProvider;
import org.eclipse.jface.viewers.StructuredViewer;
import org.eclipse.jface.viewers.TreePath;
import org.eclipse.jface.viewers.Viewer;

/**
 * An action delegate that toggles the state of its viewer to
 * show/hide System Threads.
 */
public class ShowSystemThreadsAction extends AbstractThreadsViewFilterAction {

	/**
	 * Carrier thread last seen for each suspended virtual thread, used to refresh the viewer only when the mounting actually changed.
	 */
	private final Map<JDIThread, JDIThread> fMountedCarriers = new ConcurrentHashMap<>();

	/**
	 * Set while a viewer refresh is scheduled, so that many suspend/resume events (e.g. when suspending a VM with many virtual threads) result in a
	 * single refresh.
	 */
	private final AtomicBoolean fRefreshPending = new AtomicBoolean();

	@Override
	public boolean select(Viewer viewer, Object parentElement, Object element) {
		// A carrier thread is shown as a child of the suspended virtual thread mounted on it.
		// It is hidden at any other level while that is the case, otherwise it is shown like any other system thread.
		if (JavaElementContentProvider.isShowCarrierThreads() && element instanceof JDIThread carrier && carrier.isCarrierThread()) {
			Object parent = parentElement instanceof TreePath path ? path.getLastSegment() : parentElement;
			if (parent instanceof JDIThread virtual && virtual.isVirtualThread()) {
				// always shown here, also when system threads are hidden and the carrier is running
				return true;
			}
			if (carrier.getMountedVirtualThread() != null) {
				return false;
			}
		}
		return super.select(viewer, parentElement, element);
	}

	@Override
	public void handleDebugEvents(DebugEvent[] events) {
		super.handleDebugEvents(events);
		if (!JavaElementContentProvider.isShowCarrierThreads()) {
			fMountedCarriers.clear();
			return;
		}
		// which virtual thread is mounted on a carrier changes with suspend/resume of the virtual thread, so carriers need to be re-filtered
		boolean mountingChanged = false;
		for (DebugEvent event : events) {
			if (event.getSource() instanceof JDIThread thread && thread.isVirtualThread()) {
				switch (event.getKind()) {
					case DebugEvent.SUSPEND:
						mountingChanged |= recordCarrier(thread);
						break;
					case DebugEvent.RESUME:
						// steps and evaluations are followed by a suspend, which is compared with the last known carrier
						if (!event.isStepStart() && !event.isEvaluation()) {
							mountingChanged |= fMountedCarriers.remove(thread) != null;
						}
						break;
					case DebugEvent.TERMINATE:
						mountingChanged |= fMountedCarriers.remove(thread) != null;
						break;
					default:
						break;
				}
			} else if (event.getSource() instanceof IDebugTarget target) {
				// threads do not fire events of their own when the whole VM suspends or resumes. The viewer updates the
				// target itself, only the last known carriers need to be kept up to date.
				if (event.getKind() == DebugEvent.RESUME || event.getKind() == DebugEvent.TERMINATE) {
					fMountedCarriers.keySet().removeIf(thread -> thread.getDebugTarget() == target);
				} else if (event.getKind() == DebugEvent.SUSPEND) {
					recordCarriers(target);
				}
			}
		}
		if (mountingChanged && fRefreshPending.compareAndSet(false, true)) {
			JDIDebugUIPlugin.getStandardDisplay().asyncExec(() -> {
				fRefreshPending.set(false);
				StructuredViewer viewer = getStructuredViewer();
				if (viewer != null) {
					viewer.refresh();
				}
			});
		}
	}

	/**
	 * Remembers the carrier of the given virtual thread and returns whether it changed.
	 */
	private boolean recordCarrier(JDIThread thread) {
		JDIThread carrier = thread.getCarrierThread();
		JDIThread previous = carrier == null ? fMountedCarriers.remove(thread) : fMountedCarriers.put(thread, carrier);
		return previous != carrier;
	}

	private void recordCarriers(IDebugTarget target) {
		try {
			for (IThread thread : target.getThreads()) {
				if (thread instanceof JDIThread virtual && virtual.isVirtualThread()) {
					recordCarrier(virtual);
				}
			}
		} catch (DebugException e) {
			JDIDebugUIPlugin.log(e);
		}
	}

	@Override
	protected String getPreferenceKey() {
		return IJavaDebugUIConstants.PREF_SHOW_SYSTEM_THREADS;
	}

	@Override
	protected boolean selectThread(IJavaThread thread) throws DebugException {
		// Show only non-system threads and suspended threads.
		return !thread.isSystemThread() || thread.isSuspended();
	}

	@Override
	protected boolean isCandidateThread(IJavaThread thread) throws DebugException {
		return thread.isSystemThread();
	}
}
