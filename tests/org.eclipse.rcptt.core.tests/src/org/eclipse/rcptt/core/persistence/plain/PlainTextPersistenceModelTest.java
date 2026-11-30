/*******************************************************************************
 * Copyright (c) 2025 Xored Software Inc and others.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-v20.html
 *
 * Contributors:
 *     Xored Software Inc - initial API and implementation and/or initial documentation
 *******************************************************************************/
package org.eclipse.rcptt.core.persistence.plain;

import static java.lang.System.currentTimeMillis;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

import org.eclipse.core.resources.IContainer;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IFolder;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.IResourceStatus;
import org.eclipse.core.resources.IWorkspace;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.ICoreRunnable;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Path;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.rcptt.core.model.IQ7Element;
import org.eclipse.rcptt.core.model.IQ7Folder;
import org.eclipse.rcptt.core.model.IQ7Project;
import org.eclipse.rcptt.core.model.ITestCase;
import org.eclipse.rcptt.core.nature.RcpttNature;
import org.eclipse.rcptt.core.persistence.IPersistenceModel;
import org.eclipse.rcptt.core.persistence.PersistenceManager;
import org.eclipse.rcptt.core.scenario.Scenario;
import org.eclipse.rcptt.core.scenario.ScenarioFactory;
import org.eclipse.rcptt.core.tests.NoErrorsInLog;
import org.eclipse.rcptt.core.tests.model.AbstractModelTestbase;
import org.eclipse.rcptt.core.workspace.RcpttCore;
import org.eclipse.rcptt.ecl.core.CoreFactory;
import org.eclipse.rcptt.ecl.core.Script;
import org.eclipse.rcptt.internal.core.Q7LazyResource;
import org.eclipse.rcptt.internal.core.model.Q7NamedElement;
import org.eclipse.rcptt.internal.core.model.Q7NamedElementTest;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Ignore;
import org.junit.Rule;
import org.junit.Test;

public class PlainTextPersistenceModelTest {
	private static final IWorkspace WORKSPACE = ResourcesPlugin.getWorkspace();
	
	@Rule
	public final NoErrorsInLog noResourcesErrors = new NoErrorsInLog(IWorkspace.class);
	
	@Before
	public void before() throws CoreException {
		Q7NamedElementTest.enableSyncOnAccess(false);
		for (IProject project: WORKSPACE.getRoot().getProjects()) {
			project.delete(true, true, null);
		}
	}
	
	@Test
	public void deleteDescription() throws IOException, CoreException {
		ITestCase file = createTestCase();
		URI uri = toURI(file);
		Scenario scenario = ScenarioFactory.eINSTANCE.createScenario();
		scenario.setVersion(Double.toString(RcpttCore.SCENARIO_VERSION));
		scenario.setId(EcoreUtil.generateUUID());
		scenario.setName("test");
		scenario.setDescription("description1");
		scenario = saveLoad(scenario, uri);
		Assert.assertEquals("description1", scenario.getDescription());
		scenario.setDescription(null);
		scenario = saveLoad(scenario, uri);
		Assert.assertNull(scenario.getDescription());
	}
	
	@Test
	public void returnNullWhenResourceDoesNotExist() throws IOException, CoreException, InterruptedException {
		ITestCase file = createTestCase();
		URI uri = toURI(file);
		Scenario scenario = ScenarioFactory.eINSTANCE.createScenario();
		scenario.setVersion(Double.toString(RcpttCore.SCENARIO_VERSION));
		scenario.setId(EcoreUtil.generateUUID());
		scenario.setName("test");
		scenario.setDescription("description1");
		saveLoad(scenario, uri);
		Q7LazyResource resource = new Q7LazyResource(uri);
		
		Job noise = Job.create("Delete/create", (ICoreRunnable) monitor -> {
			while (!monitor.isCanceled()) {
				file.getResource().delete(true, null); // Not the job monitor: its cancellation corrupts workspace in Eclipse 4.22 - https://bugs.eclipse.org/578725
				saveLoad(scenario, uri);
			}
		});
		noise.setPriority(Job.INTERACTIVE);
		noise.schedule(0);
		long iteration = 0;
		try {
			for (long stop = currentTimeMillis() + 1000; currentTimeMillis() < stop;) {
				IPersistenceModel model = PersistenceManager.getInstance().getModel(resource);
				if (model != null) {
					model.updateMetadata(); // should not throw
				}
			}
		} catch (Throwable e) {
			throw new AssertionError("Failed on iteration " + iteration, e);
		} finally {
			noise.cancel();
			noise.join();
		}
		assertNotFailed(noise);
	}

	/**
	 * @see https://github.com/eclipse-platform/eclipse.platform/discussions/2242
	 */
	@Test
	public void ensureResourcesSurviveConcurrency() throws IOException, CoreException, InterruptedException {
		IProject project = WORKSPACE.getRoot().getProject("project");
		project.create(null);
		project.open(null);
		IFile file = project.getFile("file.txt");
		file.create(new ByteArrayInputStream("content".getBytes()), 0, null);
		Job noise = Job.create("Delete/create", (ICoreRunnable) monitor -> {
			int i = 0;
			while (!monitor.isCanceled()) {
				file.delete(true, null); // Not the job monitor: its cancellation corrupts workspace in Eclipse 4.22 - https://bugs.eclipse.org/578725
				file.create(new ByteArrayInputStream(("content " + i).getBytes()), IResource.FORCE, null);
			}
		});
		
		noise.setPriority(Job.INTERACTIVE);
		noise.schedule();
		long iteration = 0;
		try {
			for (long stop = currentTimeMillis() + 10_000; currentTimeMillis() < stop; iteration++) {
				try (InputStream stream = file.getContents(true)) {
						stream.readAllBytes();
				} catch (CoreException e) {
					// Ignore file not found exception
					int code = e.getStatus().getCode();
					if (code == IResourceStatus.RESOURCE_NOT_LOCAL || code == IResourceStatus.RESOURCE_NOT_FOUND || code == IResourceStatus.FAILED_READ_LOCAL) {
						continue; // File does not exist errors are expected
					}
					throw new AssertionError("Error code: " + code, e);
				}
			}
		} catch (Throwable e) {
			throw new AssertionError("Failed on iteration " + iteration, e);
		} finally {
			noise.cancel();
			noise.join();
		}
		assertNotFailed(noise);
	}
	
	
	@Test
	public void createAfterDeletion() throws CoreException {
		AbstractModelTestbase.disableAutoBulid();
		ITestCase test1 = createTestCase();
		int iteration = 0;
		try {
			for (long stop = currentTimeMillis() + 2000; currentTimeMillis() < stop;) {
				String content = "script " + iteration;
				setContent(test1, content);
				assertEquals(content,  ((Script)test1.getContent()).getContent());
				test1.getResource().delete(true, null);
				iteration++;
			}
		} catch (Throwable e) {
			throw new AssertionError("Failed on iteration " + iteration, e);
		}
	}
	
	@Ignore("https://github.com/eclipse-rcptt/org.eclipse.rcptt/issues/176")
	@Test
	public void ensureNoCrosstalkBetweenDifferentFiles() throws IOException, CoreException, InterruptedException {
		IQ7Project project = getProject();
		
		Path folderPath = Path.forPosix("VeryLongDirectoryName".repeat(10)); // to defeat suffix-based id generation
		IFolder folderResource = project.getProject().getFolder(Path.forPosix("1").append(folderPath));
		create(folderResource);
		IQ7Folder folder1 = (IQ7Folder) RcpttCore.create(folderResource);
		folderResource = project.getProject().getFolder(Path.forPosix("2").append(folderPath));
		create(folderResource);
		IQ7Folder folder2 = (IQ7Folder) RcpttCore.create(folderResource);
		
		ITestCase test1 = folder1.createTestCase("test1", true, null);
		ITestCase test2 = folder2.createTestCase("test1", true, null); // Same name, different path
		
		Job noise = Job.create("Creating similar file", (ICoreRunnable) monitor -> {
			while (!monitor.isCanceled()) {
				setContent(test2, "script2");
				test2.getResource().delete(true, null); // Not the job monitor: its cancellation corrupts workspace in Eclipse 4.22 - https://bugs.eclipse.org/578725
			}
		});
		noise.setPriority(Job.INTERACTIVE);
		noise.schedule();
		try {
			int iteration = 0;
			try {
				for (long stop = currentTimeMillis() + 2000; currentTimeMillis() < stop;) {
					setContent(test1, "script1");
					assertTrue(test1.getResource().exists());
					assertTrue(test1.exists());
					assertEquals("script1",  ((Script)test1.getContent()).getContent());
					test1.getResource().delete(true, null);
					iteration++;
					IStatus noiseResult = noise.getResult();
					if (noiseResult != null) {
						throw new CoreException(noiseResult);
					}
				}
			} catch (Throwable e) {
				throw new AssertionError("Failed on iteration " + iteration, e);
			}
		} finally {
			noise.cancel();
			noise.join();
		}
		assertNotFailed(noise);
	}

	private static void assertNotFailed(Job job) throws CoreException {
		IStatus result = job.getResult();
		if (result != null && result.matches(IStatus.ERROR)) {
			throw new CoreException(result);
		}
	}

	private static void setContent(ITestCase test, String content) throws CoreException {
		create(test.getResource().getParent());
		if (!test.exists()) {
			ITestCase newTest = ((IQ7Folder)test.getParent()).createTestCase(test.getPath().removeFileExtension().lastSegment(), true, null);
			assertEquals(test, newTest);
		}
		assertTrue(test.exists());
		assertTrue(test.getResource().exists());
		ITestCase wc = (ITestCase) test.getWorkingCopy(null);
		try {
			Script script = CoreFactory.eINSTANCE.createScript();
			script.setContent(content);
			wc.setContent(script);
		} finally {
			wc.commitWorkingCopy(true, null);
			wc.discardWorkingCopy();
		}
	}

	
	private static void create(IContainer folder) throws CoreException {
		if (folder.exists()) {
			return;
		}
		create(folder.getParent());
		((IFolder)folder).create(true, true, null);
	}

	private Scenario saveLoad(Scenario scenario, URI uri) {
		Resource resource = new Q7LazyResource(uri);
		resource.setTrackingModification(true);
		resource.getContents().add(scenario);
		resource = saveLoad(resource);
		return (Scenario) resource.getContents().get(0);

	}

	private Resource saveLoad(Resource resource) {
		PersistenceManager.getInstance().saveResource(resource);
		resource = new Q7LazyResource(resource.getURI());
		IPersistenceModel model = PersistenceManager.getInstance().getModel(resource);
		if (model != null) {
			model.updateMetadata();
		}
		return resource;
	}

	private URI toURI(IQ7Element file) {
		return URI.createPlatformResourceURI(file.getPath().toString(), true);
	}

	private ITestCase createTestCase() throws CoreException { 
		return getProject().getRootFolder().createTestCase("test", true, null);
	}

	private IQ7Project getProject() throws CoreException {
		IWorkspace workspace = ResourcesPlugin.getWorkspace();
		IProject project = workspace.getRoot().getProject("x");
		if (!project.isAccessible()) {
			project.create(null);
			project.open(null);
			RcpttNature.updateProjectNature(project, true);
		}
		IQ7Project result = RcpttCore.create(project);
		assert result.exists();
		return result;
	}

}
