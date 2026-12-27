package org.eclipse.rcptt.core.tests.util;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

import org.eclipse.rcptt.util.FileUtil;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class FileUtilTest {
	@Rule
	public final TemporaryFolder temporaryFolder = new TemporaryFolder();

	private Path target;
	private Path marker;
	private Path extracted;
	private Path link;

	@Before
	public void setUp() throws IOException {
		target = temporaryFolder.newFolder("target").toPath();
		marker = Files.createFile(target.resolve("marker"));
		extracted = temporaryFolder.newFolder("extracted").toPath();
		link = createLink(extracted.resolve("Applications"), target);
	}

	@Test
	public void deleteFileWithRootFlagDoesNotFollowDirectoryLink() throws IOException {
		FileUtil.deleteFile(extracted.toFile(), false);

		assertTrue(Files.exists(extracted));
		assertFalse(Files.exists(link, LinkOption.NOFOLLOW_LINKS));
		assertTrue(Files.exists(marker));
	}

	@Test
	public void deleteFileWithRootFlagPreservesRootLinkWhenRequested() throws IOException {
		FileUtil.deleteFile(link.toFile(), false);
		assertTrue(Files.isSymbolicLink(link));
		assertTrue(Files.exists(marker));

		FileUtil.deleteFile(link.toFile(), true);
		assertFalse(Files.exists(link, LinkOption.NOFOLLOW_LINKS));
		assertTrue(Files.exists(marker));
	}

	@Test
	public void deleteFileDoesNotFollowDirectoryLink() throws IOException {
		assertTrue(FileUtil.deleteFile(extracted.toFile()));

		assertFalse(Files.exists(link, LinkOption.NOFOLLOW_LINKS));
		assertTrue(Files.exists(marker));
	}

	@Test
	public void deleteFilesDoesNotFollowDirectoryLink() throws IOException {
		assertTrue(FileUtil.deleteFiles(extracted.toFile()));

		assertFalse(Files.exists(link, LinkOption.NOFOLLOW_LINKS));
		assertTrue(Files.exists(marker));
	}

	@Test
	public void deleteFileWithRootFlagRemovesBrokenLink() throws IOException {
		Files.delete(marker);
		Files.delete(target);

		FileUtil.deleteFile(extracted.toFile(), false);

		assertFalse(Files.exists(link, LinkOption.NOFOLLOW_LINKS));
	}

	private Path createLink(Path link, Path target) throws IOException {
		try {
			return Files.createSymbolicLink(link, target);
		} catch (IOException | UnsupportedOperationException | SecurityException e) {
			Assume.assumeTrue("Cannot create symbolic links: " + e, !System.getProperty("os.name").startsWith("Windows"));
			throw e;
		}
	}
}
