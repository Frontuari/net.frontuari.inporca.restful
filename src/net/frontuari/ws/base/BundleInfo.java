/**
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, write to the Free Software Foundation, Inc.,
 * 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301 USA.
 *
 * Copyright (C) 2019 INGEINT <https://www.ingeint.com> and contributors (see README.md file).
 */

package net.frontuari.ws.base;

import java.io.InputStream;
import java.net.URL;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

/**
 * Singleton class for Bundle information
 */
public final class BundleInfo {

	private static final String ATTRIBUTE_BUNDLE_NAME = "Bundle-Name";
	private static final String ATTRIBUTE_BUNDLE_ID = "Bundle-SymbolicName";
	private static final String ATTRIBUTE_BUNDLE_VERSION = "Bundle-Version";
	private static final String ATTRIBUTE_BUNDLE_VENDOR = "Bundle-Vendor";
	private static final String ATTRIBUTE_BUNDLE_CATEGORY = "Bundle-Category";
	private static final String VALUE_BUNDLE_CATEGORY = "idempiere-plugin";
	private static final String EXPECTED_BUNDLE_SYMBOLIC_NAME = "net.frontuari.inporca.restful";

	private static BundleInfo instance = null;
	private Manifest manifest = null;

	/**
	 * Private constructor
	 */
	private BundleInfo() {
		Manifest categoryFallback = null;
		try {
			Enumeration<URL> resources = getClass().getClassLoader().getResources(JarFile.MANIFEST_NAME);
			while (resources.hasMoreElements()) {
				URL manifestPath = resources.nextElement();
				Manifest currentManifest;
				try (InputStream is = manifestPath.openStream()) {
					currentManifest = new Manifest(is);
				}
				String symbolicName = currentManifest.getMainAttributes().getValue(ATTRIBUTE_BUNDLE_ID);
				if (symbolicName != null && EXPECTED_BUNDLE_SYMBOLIC_NAME.equals(symbolicName.split(";")[0].trim())) {
					manifest = currentManifest;
					break;
				}
				if (categoryFallback == null && VALUE_BUNDLE_CATEGORY.equals(getBundleCategory(currentManifest))) {
					categoryFallback = currentManifest;
				}
			}
		} catch (Exception e) {
			manifest = new Manifest();
		}
		if (manifest == null) {
			manifest = categoryFallback != null ? categoryFallback : new Manifest();
		}
	}

	/**
	 * Create a return a BundleInfo singleton object
	 * 
	 * @return Singleton object
	 */
	private synchronized static BundleInfo getInstance() {
		if (instance == null)
			instance = new BundleInfo();
		return instance;
	}

	/**
	 * Gets the actual manifest
	 * 
	 * @return Manifest
	 */
	private Manifest getManifest() {
		return manifest;
	}

	/**
	 * Gets the actual Bundle Name
	 * 
	 * @return Bundle Name
	 */
	public static String getBundleName() {
		return getInstance().getManifest().getMainAttributes().getValue(ATTRIBUTE_BUNDLE_NAME);
	}

	/**
	 * Gets the actual Bundle Vendor
	 * 
	 * @return Bundle Vendor
	 */
	public static String getBundleVendor() {
		return getInstance().getManifest().getMainAttributes().getValue(ATTRIBUTE_BUNDLE_VENDOR);
	}

	/**
	 * Gets the actual Bundle Version
	 * 
	 * @return Bundle Version
	 */
	public static String getBundleVersion() {
		return getInstance().getManifest().getMainAttributes().getValue(ATTRIBUTE_BUNDLE_VERSION);
	}

	/**
	 * Gets the actual Bundle ID
	 * 
	 * @return Bundle ID
	 */
	public static String getBundleID() {
		try {
			return getInstance().getManifest().getMainAttributes().getValue(ATTRIBUTE_BUNDLE_ID).split(";")[0];
		} catch (Exception e) {
			return null;
		}
	}

	/**
	 * Gets VALUE_BUNDLE_CATEGORY
	 * 
	 * @param manifest
	 * 
	 * @return Bundle Category
	 */
	private String getBundleCategory(Manifest manifest) {
		return manifest.getMainAttributes().getValue(ATTRIBUTE_BUNDLE_CATEGORY);
	}

	/**
	 * Gets the bundle info as a map
	 * 
	 * @return Bundle info as a map
	 */
	public static Map<String, String> toMap() {
		Map<String, String> mapInfo = new HashMap<String, String>();
		mapInfo.put("BundleID", getBundleID());
		mapInfo.put("BundleVersion", getBundleVersion());
		mapInfo.put("BundleVendor", getBundleVendor());
		mapInfo.put("BundleName", getBundleName());
		return mapInfo;
	}

}
