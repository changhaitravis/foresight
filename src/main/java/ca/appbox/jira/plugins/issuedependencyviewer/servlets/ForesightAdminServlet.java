package ca.appbox.jira.plugins.issuedependencyviewer.servlets;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import ca.appbox.jira.plugins.issuedependencyviewer.settings.JiraDefaultIssueTypes;

import com.atlassian.jira.config.ConstantsManager;
import com.atlassian.jira.issue.issuetype.IssueType;
import com.atlassian.sal.api.auth.LoginUriProvider;
import com.atlassian.sal.api.pluginsettings.PluginSettings;
import com.atlassian.sal.api.pluginsettings.PluginSettingsFactory;
import com.atlassian.sal.api.user.UserManager;
import com.atlassian.sal.api.user.UserProfile;
import com.atlassian.templaterenderer.TemplateRenderer;
import com.google.common.collect.Maps;

public class ForesightAdminServlet extends HttpServlet {

	private static final long serialVersionUID = 1L;
	private final UserManager userManager;
	private final TemplateRenderer renderer;
	private final LoginUriProvider loginUriProvider;
	private final ConstantsManager constantsManager;
	private final PluginSettingsFactory pluginSettingsFactory;
	private static final String PLUGIN_STORAGE_KEY = "ca.appbox.jira.plugins.issuedependencyviewer.colors";

	public ForesightAdminServlet(UserManager userManager, LoginUriProvider loginUriProvider, 
			TemplateRenderer renderer, ConstantsManager constantsManager, PluginSettingsFactory pluginSettingsFactory) {
		this.userManager = userManager;
		this.loginUriProvider = loginUriProvider;
		this.renderer = renderer;
		this.constantsManager = constantsManager;
		this.pluginSettingsFactory = pluginSettingsFactory;
	}

	@Override
	public void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException, ServletException {
		UserProfile userProfile = userManager.getRemoteUser(request);
		if (userProfile == null || !userManager.isSystemAdmin(userProfile.getUserKey())) {
			redirectToLogin(request, response);
			return;
		}

		List<IssueType> allIssueTypes = new ArrayList<IssueType>(constantsManager.getAllIssueTypeObjects());
		PluginSettings pluginSettings = pluginSettingsFactory.createGlobalSettings();
		Map<String, Object> context = issueColorMap(allIssueTypes, pluginSettings);

		Map<String, Object> vContext = Maps.newHashMap();
		vContext.put("context", context);

		response.setContentType("text/html;charset=utf-8");
		renderer.render("templates/admin.vm", vContext, response.getWriter());
	}

	@Override
	protected void doPost(HttpServletRequest req, HttpServletResponse response) throws ServletException, IOException {
		UserProfile userProfile = userManager.getRemoteUser(req);
		if (userProfile == null || !userManager.isSystemAdmin(userProfile.getUserKey())) {
			redirectToLogin(req, response);
			return;
		}

		PluginSettings pluginSettings = pluginSettingsFactory.createGlobalSettings();
		List<IssueType> allIssueTypes = new ArrayList<IssueType>(constantsManager.getAllIssueTypeObjects());

		for (IssueType currentIssueType : allIssueTypes) {
			String currentIssueTypeName = currentIssueType.getName();
			String colorVal = req.getParameter(currentIssueTypeName);
			if (colorVal != null && !colorVal.trim().isEmpty()) {
				pluginSettings.put(PLUGIN_STORAGE_KEY + "." + currentIssueTypeName, colorVal.trim());
			}
		}
		response.sendRedirect("foresight-admin");
	}

	private Map<String, Object> issueColorMap(List<IssueType> allIssueTypes, PluginSettings pluginSettings) {
		Map<String, Object> context = Maps.newHashMap();
		for (IssueType currentIssueType : allIssueTypes) {
			String currentIssueTypeName = currentIssueType.getName();
			if (pluginSettings.get(PLUGIN_STORAGE_KEY + "." + currentIssueTypeName) == null) {
				String noColor = JiraDefaultIssueTypes.fromJiraName(currentIssueTypeName).getColorCode();
				pluginSettings.put(PLUGIN_STORAGE_KEY + "." + currentIssueTypeName, noColor);
			}
			context.put(currentIssueTypeName, pluginSettings.get(PLUGIN_STORAGE_KEY + "." + currentIssueTypeName));
		}
		return context;
	}

	private void redirectToLogin(HttpServletRequest request, HttpServletResponse response) throws IOException {
		response.sendRedirect(loginUriProvider.getLoginUri(getUri(request)).toASCIIString());
	}

	private URI getUri(HttpServletRequest request) {
		StringBuffer builder = request.getRequestURL();
		if (request.getQueryString() != null) {
			builder.append("?");
			builder.append(request.getQueryString());
		}
		return URI.create(builder.toString());
	}
}
