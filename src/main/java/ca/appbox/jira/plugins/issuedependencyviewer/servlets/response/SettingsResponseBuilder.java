package ca.appbox.jira.plugins.issuedependencyviewer.servlets.response;

import java.util.HashMap;
import java.util.Map;

import ca.appbox.jira.plugins.issuedependencyviewer.settings.ForesightSettings;

import com.google.gson.Gson;

/**
 * Builds the json representation of the add-on's configurations.
 */
public class SettingsResponseBuilder {

	public String toJson(ForesightSettings pluginSettings) {
		Map<String, Object> root = new HashMap<String, Object>();
		Map<String, String> colors = (pluginSettings != null) ? pluginSettings.getColorCodesByIssueTypes() : new HashMap<String, String>();
		root.put("nodecolors", colors);

		Gson gson = new Gson();
		return gson.toJson(root);
	}
}
