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

package org.springframework.web.reactive.function.server;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URL;
import java.util.Collections;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.web.testfixture.http.server.reactive.MockServerHttpRequest;
import org.springframework.web.testfixture.server.MockServerWebExchange;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Arjen Poutsma
 */
public class PathResourceLookupFunctionTests {

	private final PathResourceLookupFunction function =
			new PathResourceLookupFunction("/**", new ClassPathResource(""));

	@Test
	public void normal() throws Exception {
		ClassPathResource location = new ClassPathResource("org/springframework/web/reactive/function/server/");

		PathResourceLookupFunction
				function = new PathResourceLookupFunction("/resources/**", location);
		MockServerHttpRequest mockRequest = MockServerHttpRequest.get("https://localhost/resources/response.txt").build();
		ServerRequest request = new DefaultServerRequest(MockServerWebExchange.from(mockRequest), Collections.emptyList());
		Mono<Resource> result = function.apply(request);

		File expected = new ClassPathResource("response.txt", getClass()).getFile();
		StepVerifier.create(result)
				.expectNextMatches(resource -> {
					try {
						return expected.equals(resource.getFile());
					}
					catch (IOException ex) {
						return false;
					}
				})
				.expectComplete()
				.verify();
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
	@Test
	public void subPath() throws Exception {
		ClassPathResource location = new ClassPathResource("org/springframework/web/reactive/function/server/");

		PathResourceLookupFunction function = new PathResourceLookupFunction("/resources/**", location);
		MockServerHttpRequest mockRequest = MockServerHttpRequest.get("https://localhost/resources/child/response.txt").build();
		ServerRequest request = new DefaultServerRequest(MockServerWebExchange.from(mockRequest), Collections.emptyList());
		Mono<Resource> result = function.apply(request);
		String path = "org/springframework/web/reactive/function/server/child/response.txt";
		File expected = new ClassPathResource(path).getFile();
		StepVerifier.create(result)
				.expectNextMatches(resource -> {
					try {
						return expected.equals(resource.getFile());
					}
					catch (IOException ex) {
						return false;
					}
				})
				.expectComplete()
				.verify();
	}

	@Test
	public void notFound() throws Exception {
		ClassPathResource location = new ClassPathResource("org/springframework/web/reactive/function/server/");

		PathResourceLookupFunction function = new PathResourceLookupFunction("/resources/**", location);
		MockServerHttpRequest mockRequest = MockServerHttpRequest.get("https://example.com").build();
		ServerRequest request = new DefaultServerRequest(MockServerWebExchange.from(mockRequest), Collections.emptyList());
		Mono<Resource> result = function.apply(request);
		StepVerifier.create(result)
				.expectComplete()
				.verify();
	}

	@Test
	public void composeResourceLookupFunction() throws Exception {
		ClassPathResource defaultResource = new ClassPathResource("response.txt", getClass());

		Function<ServerRequest, Mono<Resource>> lookupFunction =
				new PathResourceLookupFunction("/resources/**",
						new ClassPathResource("org/springframework/web/reactive/function/server/"));

		Function<ServerRequest, Mono<Resource>> customLookupFunction =
				lookupFunction.andThen(resourceMono -> resourceMono
								.switchIfEmpty(Mono.just(defaultResource)));

		MockServerHttpRequest mockRequest = MockServerHttpRequest.get("https://localhost/resources/foo").build();
		ServerRequest request = new DefaultServerRequest(MockServerWebExchange.from(mockRequest), Collections.emptyList());

		Mono<Resource> result = customLookupFunction.apply(request);
		StepVerifier.create(result)
				.expectNextMatches(resource -> {
					try {
						return defaultResource.getFile().equals(resource.getFile());
					}
					catch (IOException ex) {
						return false;
					}
				})
				.expectComplete()
				.verify();
	}

}
