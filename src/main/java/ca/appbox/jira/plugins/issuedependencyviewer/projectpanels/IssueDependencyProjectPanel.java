package ca.appbox.jira.plugins.issuedependencyviewer.projectpanels;

import com.atlassian.jira.plugin.projectpanel.ProjectTabPanel;
import com.atlassian.jira.plugin.projectpanel.ProjectTabPanelModuleDescriptor;
import com.atlassian.jira.plugin.projectpanel.impl.AbstractProjectTabPanel;
import com.atlassian.jira.project.Project;
import com.atlassian.jira.project.browse.BrowseContext;

public final class IssueDependencyProjectPanel extends AbstractProjectTabPanel implements ProjectTabPanel {

	private static final String PROJECT_PANEL_VELOCITY_TEMPLATE = "project-dependency-graph-panel.vm";
	private ProjectTabPanelModuleDescriptor projectTabPanelModuleDescriptor;

	public IssueDependencyProjectPanel() {
	}

	@Override
	public void init(ProjectTabPanelModuleDescriptor descriptor) {
		super.init(descriptor);
		this.projectTabPanelModuleDescriptor = descriptor;
	}

	@Override
	public String getHtml(BrowseContext ctx) {
		Project project = ctx.getProject();
		String projectHtml = "<input type=\"hidden\" id=\"foresightProjectId\" name=\"projectId\" value=\"" + project.getId() + "\"/>";
		return projectHtml + projectTabPanelModuleDescriptor.getHtml(PROJECT_PANEL_VELOCITY_TEMPLATE);
	}

	@Override
	public boolean showPanel(BrowseContext ctx) {
		return true;
	}
}
