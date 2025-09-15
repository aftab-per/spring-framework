/*
 * Copyright 2002-2020 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.springframework.web.servlet.function;

import java.io.File;
import java.util.Collections;
import java.util.Optional;
import java.util.function.Function;
import java.lang.reflect.Method;
import java.net.URL;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.UrlResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.handler.PathPatternsTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Arjen Poutsma
 */
class PathResourceLookupFunctionTests {

	private final PathResourceLookupFunction function =
			new PathResourceLookupFunction("/**", new ClassPathResource(""));

	@Test
	void normal() throws Exception {
		ClassPathResource location = new ClassPathResource("org/springframework/web/servlet/function/");
		PathResourceLookupFunction function = new PathResourceLookupFunction("/resources/**", location);
		ServerRequest request = initRequest("GET", "/resources/response.txt");

		Optional<Resource> result = function.apply(request);
		assertThat(result.isPresent()).isTrue();

		File expected = new ClassPathResource("response.txt", getClass()).getFile();
		assertThat(result.get().getFile()).isEqualTo(expected);
	}

	@Test
	void subPath() throws Exception {
		ClassPathResource location = new ClassPathResource("org/springframework/web/servlet/function/");
		PathResourceLookupFunction function = new PathResourceLookupFunction("/resources/**", location);
		ServerRequest request = initRequest("GET", "/resources/child/response.txt");

		Optional<Resource> result = function.apply(request);
		assertThat(result.isPresent()).isTrue();

		File expected = new ClassPathResource("org/springframework/web/servlet/function/child/response.txt").getFile();
		assertThat(result.get().getFile()).isEqualTo(expected);
	}

	@Test
	void notFound() {
		ClassPathResource location = new ClassPathResource("org/springframework/web/reactive/function/server/");
		PathResourceLookupFunction function = new PathResourceLookupFunction("/resources/**", location);
		ServerRequest request = initRequest("GET", "/resources/foo.txt");

		Optional<Resource> result = function.apply(request);
		assertThat(result.isPresent()).isFalse();
	}

	@Test
	void composeResourceLookupFunction() throws Exception {
		ClassPathResource defaultResource = new ClassPathResource("response.txt", getClass());

		Function<ServerRequest, Optional<Resource>> lookupFunction =
				new PathResourceLookupFunction("/resources/**",
						new ClassPathResource("org/springframework/web/servlet/function/"));

		Function<ServerRequest, Optional<Resource>> customLookupFunction =
				lookupFunction.andThen((Optional<Resource> optionalResource) -> {
					if (optionalResource.isPresent()) {
						return optionalResource;
					}
					else {
						return Optional.of(defaultResource);
					}
				});

		ServerRequest request = initRequest("GET", "/resources/foo");

		Optional<Resource> result = customLookupFunction.apply(request);
		assertThat(result.isPresent()).isTrue();

		assertThat(result.get().getFile()).isEqualTo(defaultResource.getFile());
	}

	private ServerRequest initRequest(String httpMethod, String requestUri) {
		return new DefaultServerRequest(
				PathPatternsTestUtils.initRequest(httpMethod, requestUri, true),
				Collections.emptyList());
	}
	@Test
	void constructorShouldCreateWithValidArguments() {
		String pattern = "/resources/**";
		ClassPathResource location = new ClassPathResource("test");

		PathResourceLookupFunction function =
				new PathResourceLookupFunction(pattern, location);

		assertNotNull(function, "Function should not be null");
		// toString() includes both pattern and location, so we can assert indirectly
		String description = function.toString();
		assertTrue(description.contains(pattern));
		assertTrue(description.contains("test"));
	}

	@Test
	void constructorShouldRejectEmptyPattern() {
		ClassPathResource location = new ClassPathResource("test");
		assertThrows(IllegalArgumentException.class,
				() -> new PathResourceLookupFunction("", location));
	}

	@Test
	void constructorShouldRejectNullLocation() {
		assertThrows(IllegalArgumentException.class,
				() -> new PathResourceLookupFunction("/resources/**", null));
	}
	@Test
	void testCleanDuplicateSlashes() throws Exception {
		Method method = PathResourceLookupFunction.class.getDeclaredMethod("cleanDuplicateSlashes", String.class);
		method.setAccessible(true);

		String result1 = (String) method.invoke(function, "//foo//bar///baz");
		assertEquals("/foo/bar/baz", result1, "Should remove duplicate slashes");

		String result2 = (String) method.invoke(function, "foo/bar");
		assertEquals("foo/bar", result2, "Should keep single slashes untouched");

		String result3 = (String) method.invoke(function, "////");
		assertEquals("/", result3, "Multiple slashes should reduce to one");
	}

	@Test
	void testCleanLeadingSlash() throws Exception {
		Method method = PathResourceLookupFunction.class.getDeclaredMethod("cleanLeadingSlash", String.class);
		method.setAccessible(true);

		String result1 = (String) method.invoke(function, "   /foo/bar");
		assertEquals("/foo/bar", result1, "Should trim leading spaces + slash");

		String result2 = (String) method.invoke(function, "/foo/bar");
		assertEquals("/foo/bar", result2, "Should leave clean path untouched");

		String result3 = (String) method.invoke(function, "   //foo");
		assertEquals("/foo", result3, "Multiple leading slashes reduced to one");

		String result4 = (String) method.invoke(function, "    ");
		assertEquals("", result4, "Empty or spaces-only path should return empty string");

		String result5 = (String) method.invoke(function, "/");
		assertEquals("/", result5, "Single slash should remain slash");
	}
	// ---- isInvalidEncodedInputPath ----
	@Test
	void testInvalidEncodedInputPathWithTraversal() throws Exception {
		Method method = PathResourceLookupFunction.class
				.getDeclaredMethod("isInvalidEncodedInputPath", String.class);
		method.setAccessible(true);

		boolean result = (boolean) method.invoke(function, "%2e%2e/secret");
		assertTrue(result, "Should detect path traversal after decoding");
	}

	@Test
	void testInvalidEncodedInputPathSafe() throws Exception {
		Method method = PathResourceLookupFunction.class
				.getDeclaredMethod("isInvalidEncodedInputPath", String.class);
		method.setAccessible(true);

		boolean result = (boolean) method.invoke(function, "foo%20bar");
		assertFalse(result, "Normal encoded path should not be invalid");
	}

	// ---- isInvalidEncodedResourcePath ----
	@Test
	void testInvalidEncodedResourcePathTraversal() throws Exception {
		Method method = PathResourceLookupFunction.class
				.getDeclaredMethod("isInvalidEncodedResourcePath", String.class);
		method.setAccessible(true);

		boolean result = (boolean) method.invoke(function, "%2e%2e%2fsecret.txt");
		assertTrue(result, "Should flag invalid resource path with traversal");
	}

	@Test
	void testInvalidEncodedResourcePathSafe() throws Exception {
		Method method = PathResourceLookupFunction.class
				.getDeclaredMethod("isInvalidEncodedResourcePath", String.class);
		method.setAccessible(true);

		boolean result = (boolean) method.invoke(function, "images%2Flogo.png");
		assertFalse(result, "Safe encoded resource path should be valid");
	}

	// ---- isResourceUnderLocation ----
	@Test
	void testResourceUnderLocation_ClassPath() throws Exception {
		Method method = PathResourceLookupFunction.class
				.getDeclaredMethod("isResourceUnderLocation", Resource.class);
		method.setAccessible(true);

		Resource res = new ClassPathResource("test/data.txt");
		boolean result = (boolean) method.invoke(function, res);
		assertTrue(result, "Classpath resource under same location should be valid");
	}

	@Test
	void testResourceUnderLocation_UrlResource() throws Exception {
		Method method = PathResourceLookupFunction.class
				.getDeclaredMethod("isResourceUnderLocation", Resource.class);
		method.setAccessible(true);

		Resource location = new UrlResource(new URL("https://example.com/resources/"));
		PathResourceLookupFunction func = new PathResourceLookupFunction("/**", location);

		Resource res = new UrlResource(new URL("https://example.com/resources/logo.png"));
		boolean result = (boolean) method.invoke(func, res);
		assertTrue(result, "URL resource inside location should be valid");
	}

	@Test
	void testResourceOutsideLocation_ShouldBeFalse() throws Exception {
		Method method = PathResourceLookupFunction.class
				.getDeclaredMethod("isResourceUnderLocation", Resource.class);
		method.setAccessible(true);

		Resource location = new UrlResource(new URL("https://example.com/resources/"));
		PathResourceLookupFunction func = new PathResourceLookupFunction("/**", location);

		Resource res = new UrlResource(new URL("https://evil.com/malware.png"));
		boolean result = (boolean) method.invoke(func, res);
		assertFalse(result, "Resource outside base location should be invalid");
	}

}
