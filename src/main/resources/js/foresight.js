var pluginSettings;
var viewType;
var foresightFiltersLoaded = false;
var activeSimulation = null;

function update_plugin_settings() {
	AJS.$.get(contextPath + "/plugins/servlet/foresight-settings", function(data) {
		pluginSettings = JSON.parse(data);
		show_legend();
	});
}

function update_description_types() {
	var descriptionType = AJS.$('#dependencyDescriptionTypes').val();
	d3.selectAll(".dependency-link")
		.text(function(d) {
			if (descriptionType == 'inward') {
				return d.inward;
			}
			if (descriptionType == 'outward') {
				return d.outward;
			}
			if (descriptionType == 'name') {
				return d.name;
			}
			return "";
		});
}

function load_filter_options(projectId) {
	var filterUrl = contextPath + "/plugins/servlet/foresight-dependency-graph?action=filters";
	if (projectId) {
		filterUrl += "&currentProjectId=" + projectId;
	}
	
	AJS.$.get(filterUrl, function(data) {
		var filterData = (typeof data === 'string') ? JSON.parse(data) : data;
		
		// Populate Version Filter (Issue #12)
		var $versionSelect = AJS.$("#foresightVersionFilter");
		if ($versionSelect.length > 0 && filterData.versions) {
			var currentSelectedVersion = $versionSelect.val() || "all";
			$versionSelect.empty();
			$versionSelect.append(AJS.$("<option></option>").attr("value", "all").text("All Versions"));
			filterData.versions.forEach(function(v) {
				var label = v.name + (v.released ? " (Released)" : "");
				$versionSelect.append(AJS.$("<option></option>").attr("value", v.id).text(label));
			});
			$versionSelect.val(currentSelectedVersion);
		}
		
		// Populate Relationship Types Filter (Issue #16)
		var $relSelect = AJS.$("#foresightRelationshipFilter");
		if ($relSelect.length > 0 && filterData.relationshipTypes) {
			var currentSelectedRel = $relSelect.val() || "all";
			$relSelect.empty();
			$relSelect.append(AJS.$("<option></option>").attr("value", "all").text("All Relationship Types"));
			filterData.relationshipTypes.forEach(function(r) {
				var label = r.name + " (" + (r.outward || "") + " / " + (r.inward || "") + ")";
				$relSelect.append(AJS.$("<option></option>").attr("value", r.name).text(label));
			});
			$relSelect.val(currentSelectedRel);
		}
		
		foresightFiltersLoaded = true;
	});
}

function show_graph() {
	update_plugin_settings();

	var issue_id;
	var project_id;

	switch (viewType) {
		case 'issueNav':
			issue_id = JIRA.IssueNavigator.getSelectedIssueId();
			break;
		case 'projectTab':
			if (typeof JIRA !== 'undefined' && JIRA.API && JIRA.API.Projects && JIRA.API.Projects.getCurrentProjectId) {
				project_id = JIRA.API.Projects.getCurrentProjectId();
			}
			if (!project_id) {
				project_id = AJS.$("input[name=projectId]").val() || AJS.$("#foresightProjectId").val();
			}
			break;
		case 'issue':
			if (typeof JIRA !== 'undefined' && JIRA.Issue && JIRA.Issue.getIssueId) {
				issue_id = JIRA.Issue.getIssueId();
			}
			if (!issue_id) {
				issue_id = AJS.$("input[name=id]").val();
			}
			break;
	}

	if (!project_id) {
		project_id = AJS.$("input[name=projectId]").val() || AJS.$("#foresightProjectId").val();
	}
	if (!issue_id) {
		issue_id = AJS.$("input[name=id]").val();
	}

	if (!foresightFiltersLoaded && project_id) {
		load_filter_options(project_id);
	} else if (!foresightFiltersLoaded) {
		load_filter_options(null);
	}

	var includeInwardLinks = AJS.$("#issue-dependency-viewer-form input[name=includeInward]").is(':checked');
	var includeOutwardLinks = AJS.$("#issue-dependency-viewer-form input[name=includeOutward]").is(':checked');
	var includeSystemLinks = AJS.$("#issue-dependency-viewer-form input[name=includeSystemLinks]").is(':checked');
	var versionId = AJS.$("#foresightVersionFilter").val();
	var relationshipType = AJS.$("#foresightRelationshipFilter").val();
	var rendererType = AJS.$("#foresightRendererSelect").val() || "webgl";

	var requestUrl = contextPath + "/plugins/servlet/foresight-dependency-graph"
		+ "?currentIssueId=" + (issue_id || "")
		+ "&currentProjectId=" + (project_id || "")
		+ "&includeOutward=" + includeOutwardLinks
		+ "&includeInward=" + includeInwardLinks
		+ "&includeSystemLinks=" + includeSystemLinks;

	if (versionId && versionId !== "all") {
		requestUrl += "&versionId=" + encodeURIComponent(versionId);
	}
	if (relationshipType && relationshipType !== "all") {
		requestUrl += "&relationshipTypes=" + encodeURIComponent(relationshipType);
	}

	AJS.$.get(requestUrl, function(data) {
		if (data === undefined || data === "") {
			return;
		}

		var graph = (typeof data === 'string') ? JSON.parse(data) : data;
		if (!graph || !graph.nodes) {
			return;
		}

		if (rendererType === "webgl") {
			render_webgl_graph(graph, issue_id);
		} else {
			render_svg_graph(graph, issue_id);
		}
	});
}

/**
 * WebGL / Canvas High-Performance Renderer (Issue #15)
 * Handles large graphs (300+ nodes) smoothly with force simulation, zoom, pan, and tooltips.
 */
function render_webgl_graph(graph, currentIssueId) {
	var container = d3.select('#issue-dependency-viewer-graph-container');
	container.selectAll("*").remove();

	var containerEl = document.getElementById('issue-dependency-viewer-graph-container');
	var width = containerEl.clientWidth || 960;
	var height = Math.max(600, Math.min(1200, graph.nodes.length * 6 + 400));
	containerEl.style.height = height + "px";

	var canvas = container.append('canvas')
		.attr('id', 'foresight-webgl-canvas')
		.attr('width', width)
		.attr('height', height)
		.node();

	var ctx = canvas.getContext('2d');

	// Tooltip element
	var tooltip = container.append('div')
		.attr('class', 'foresight-tooltip')
		.node();

	var nodes = graph.nodes;
	var links = graph.links;

	var baseRadius = 7;
	var transform = { x: 0, y: 0, k: 1 };
	var hoveredNode = null;
	var draggedNode = null;

	if (activeSimulation) {
		activeSimulation.stop();
	}

	var force = d3.layout.force()
		.nodes(nodes)
		.links(links)
		.size([width, height])
		.linkDistance(140)
		.charge(nodes.length > 200 ? -250 : -180)
		.gravity(0.08)
		.friction(0.85)
		.on("tick", draw)
		.start();

	activeSimulation = force;

	function getNodeColor(node) {
		if (pluginSettings && pluginSettings.nodecolors && pluginSettings.nodecolors[node.type]) {
			return pluginSettings.nodecolors[node.type];
		}
		return "#4a6785";
	}

	function isResolved(node) {
		return node.status === 'Resolved' || node.status === 'Closed' || node.status === 'Done';
	}

	function draw() {
		ctx.save();
		ctx.clearRect(0, 0, width, height);

		ctx.translate(transform.x, transform.y);
		ctx.scale(transform.k, transform.k);

		var descType = AJS.$('#dependencyDescriptionTypes').val() || "none";

		// Draw Links
		links.forEach(function(l) {
			var s = l.source;
			var t = l.target;
			if (!s || !t) return;

			ctx.beginPath();
			ctx.moveTo(s.x, s.y);
			ctx.lineTo(t.x, t.y);

			if (l.systemLink) {
				ctx.setLineDash([4, 4]);
				ctx.strokeStyle = "rgba(120, 120, 120, 0.7)";
			} else {
				ctx.setLineDash([]);
				ctx.strokeStyle = "rgba(80, 80, 80, 0.75)";
			}
			ctx.lineWidth = 1.5;
			ctx.stroke();
			ctx.setLineDash([]);

			// Draw arrow head
			var angle = Math.atan2(t.y - s.y, t.x - s.x);
			var targetRadius = (currentIssueId && t.key == currentIssueId) ? baseRadius * 2 : baseRadius;
			var arrowX = t.x - Math.cos(angle) * (targetRadius + 2);
			var arrowY = t.y - Math.sin(angle) * (targetRadius + 2);
			var arrowLength = 9;

			ctx.beginPath();
			ctx.moveTo(arrowX, arrowY);
			ctx.lineTo(arrowX - arrowLength * Math.cos(angle - Math.PI / 6), arrowY - arrowLength * Math.sin(angle - Math.PI / 6));
			ctx.lineTo(arrowX - arrowLength * Math.cos(angle + Math.PI / 6), arrowY - arrowLength * Math.sin(angle + Math.PI / 6));
			ctx.closePath();
			ctx.fillStyle = l.systemLink ? "#888" : "#444";
			ctx.fill();

			// Draw link descriptions
			if (descType !== "none") {
				var labelText = "";
				if (descType === "name") labelText = l.name || "";
				else if (descType === "inward") labelText = l.inward || "";
				else if (descType === "outward") labelText = l.outward || "";

				if (labelText) {
					var midX = (s.x + t.x) / 2;
					var midY = (s.y + t.y) / 2;
					ctx.font = "11px sans-serif";
					ctx.fillStyle = "#555";
					ctx.textAlign = "center";
					ctx.fillText(labelText, midX, midY - 4);
				}
			}
		});

		// Draw Nodes
		nodes.forEach(function(n) {
			var isCurrent = (currentIssueId && n.key == currentIssueId);
			var r = isCurrent ? baseRadius * 2 : baseRadius;
			var resolved = isResolved(n);

			ctx.beginPath();
			ctx.arc(n.x, n.y, r, 0, 2 * Math.PI);

			ctx.fillStyle = getNodeColor(n);
			ctx.globalAlpha = resolved ? 0.5 : 1.0;
			ctx.fill();

			ctx.lineWidth = (hoveredNode === n) ? 3 : 1.5;
			ctx.strokeStyle = (hoveredNode === n) ? "#0052cc" : "#222";
			ctx.stroke();
			ctx.globalAlpha = 1.0;

			// Node Label
			if (!isCurrent) {
				ctx.font = "12px sans-serif";
				ctx.fillStyle = resolved ? "#999" : "#172b4d";
				ctx.textAlign = "left";
				ctx.fillText(n.name, n.x + r + 4, n.y + 4);

				if (resolved) {
					var textWidth = ctx.measureText(n.name).width;
					ctx.beginPath();
					ctx.moveTo(n.x + r + 4, n.y);
					ctx.lineTo(n.x + r + 4 + textWidth, n.y);
					ctx.strokeStyle = "#888";
					ctx.lineWidth = 1;
					ctx.stroke();
				}
			}
		});

		ctx.restore();
	}

	function screenToWorld(sx, sy) {
		var rect = canvas.getBoundingClientRect();
		var x = (sx - rect.left - transform.x) / transform.k;
		var y = (sy - rect.top - transform.y) / transform.k;
		return { x: x, y: y };
	}

	function findNodeAt(sx, sy) {
		var pos = screenToWorld(sx, sy);
		for (var i = nodes.length - 1; i >= 0; i--) {
			var n = nodes[i];
			var r = (currentIssueId && n.key == currentIssueId) ? baseRadius * 2 : baseRadius;
			var dx = n.x - pos.x;
			var dy = n.y - pos.y;
			if (dx * dx + dy * dy <= (r + 4) * (r + 4)) {
				return n;
			}
		}
		return null;
	}

	// Pan and Zoom
	var isPanning = false;
	var panStart = { x: 0, y: 0 };

	canvas.addEventListener('mousedown', function(e) {
		var hit = findNodeAt(e.clientX, e.clientY);
		if (hit) {
			draggedNode = hit;
			draggedNode.fixed = true;
		} else {
			isPanning = true;
			panStart.x = e.clientX - transform.x;
			panStart.y = e.clientY - transform.y;
		}
	});

	window.addEventListener('mousemove', function(e) {
		if (draggedNode) {
			var pos = screenToWorld(e.clientX, e.clientY);
			draggedNode.x = draggedNode.px = pos.x;
			draggedNode.y = draggedNode.py = pos.y;
			force.resume();
			draw();
			return;
		}

		if (isPanning) {
			transform.x = e.clientX - panStart.x;
			transform.y = e.clientY - panStart.y;
			draw();
			return;
		}

		// Tooltip and hover highlight
		var hit = findNodeAt(e.clientX, e.clientY);
		if (hit !== hoveredNode) {
			hoveredNode = hit;
			draw();
		}

		if (hoveredNode) {
			var rect = canvas.getBoundingClientRect();
			tooltip.style.display = "block";
			tooltip.style.left = (e.clientX - rect.left + 15) + "px";
			tooltip.style.top = (e.clientY - rect.top + 15) + "px";
			tooltip.innerHTML = "<strong>" + hoveredNode.name + "</strong> (" + (hoveredNode.type || "Issue") + ")<br/>"
				+ "Status: " + (hoveredNode.status || "Unknown") + "<br/>"
				+ (hoveredNode.summary || "");
		} else {
			tooltip.style.display = "none";
		}
	});

	window.addEventListener('mouseup', function(e) {
		if (draggedNode) {
			draggedNode = null;
		}
		isPanning = false;
	});

	canvas.addEventListener('click', function(e) {
		var hit = findNodeAt(e.clientX, e.clientY);
		if (hit) {
			window.open(contextPath + "/browse/" + hit.name, "_blank");
		}
	});

	canvas.addEventListener('wheel', function(e) {
		e.preventDefault();
		var zoomFactor = e.deltaY < 0 ? 1.1 : 0.9;
		var mousePos = { x: e.clientX, y: e.clientY };
		var rect = canvas.getBoundingClientRect();
		var mouseWorld = screenToWorld(mousePos.x, mousePos.y);

		transform.k = Math.max(0.2, Math.min(4.0, transform.k * zoomFactor));
		transform.x = (mousePos.x - rect.left) - mouseWorld.x * transform.k;
		transform.y = (mousePos.y - rect.top) - mouseWorld.y * transform.k;

		draw();
	});
}

/**
 * Standard SVG / D3 Renderer
 */
function render_svg_graph(graph, issue_id) {
	d3.select("#issue-dependency-viewer-graph").remove();
	d3.select("#foresight-webgl-canvas").remove();

	var radius = 7;
	var resolutions = {
		0: {w: 640, h: 640},
		50:{w: 800, h: 800}, 
		100:{w: 1024, h: 1024}, 
		150:{w:1400, h:1400}, 
		250:{w:1600, h:1600}, 
		375:{w:2048, h:2048},
		750:{w:2560, h:2560},
		1250:{w:3200, h:3200},
		2500:{w:4096, h:4096}
	};

	var optimalRes;
	for (var res in resolutions) {
		if (!optimalRes || graph.nodes.length >= res) {
			optimalRes = resolutions[res];
		}
	}

	var height = optimalRes.h;
	var width = optimalRes.w;

	var container = d3.select('#issue-dependency-viewer-graph-container');
	container.selectAll("*").remove();

	var svg = container.append('svg:svg')
		.attr("id", "issue-dependency-viewer-graph")
		.attr("viewBox", "0 0 " + width + " " + height)
		.attr("preserveAspectRatio", "xMidYMid meet");

	var links = graph.links;
	var nodes = graph.nodes;

	if (activeSimulation) {
		activeSimulation.stop();
	}

	var force = d3.layout.force()
		.nodes(nodes)
		.links(links)
		.size([width, height])
		.linkDistance(120)
		.charge(-150)
		.gravity(0.1)
		.distance(100)
		.on("tick", tick)
		.start();

	activeSimulation = force;

	var node_drag = d3.behavior.drag()
		.on("dragstart", dragstart)
		.on("drag", dragmove)
		.on("dragend", dragend);

	function dragstart(d, i) {
		force.stop();
	}

	function dragmove(d, i) {
		d.px += d3.event.dx;
		d.py += d3.event.dy;
		d.x += d3.event.dx;
		d.y += d3.event.dy; 
		tick();
	}

	function dragend(d, i) {
		d.fixed = true;
		d.x = Math.max(radius, Math.min(width - radius, d.x));
		d.px = d.x;
		d.y = Math.max(radius, Math.min(height - radius, d.y));
		d.py = d.y;
		tick();
		force.resume();
	}

	svg.append("svg:defs").selectAll("marker")
		.data(["resolved"])
		.enter().append("svg:marker")
		.attr("id", String)
		.attr("viewBox", "0 -5 10 10")
		.attr("refX", 15)
		.attr("refY", -1.5)
		.attr("markerWidth", 6)
		.attr("markerHeight", 6)
		.attr("orient", "auto")
		.append("svg:path")
		.attr("d", "M0,-5L10,0L0,5");

	svg.append("svg:defs").selectAll("marker")
		.data(["this"])
		.enter().append("svg:marker")
		.attr("id", String)
		.attr("viewBox", "0 -5 10 10")
		.attr("refX", 18)
		.attr("refY", -2)
		.attr("markerWidth", 9)
		.attr("markerHeight", 9)
		.attr("orient", "auto")
		.append("svg:path")
		.attr("d", "M0,-5L10,0L0,5");

	var path = svg.append("svg:g").selectAll("path")
		.data(force.links())
		.enter().append("svg:path")
		.attr("class", function(d) {
			if (d.systemLink) {
				return "foresight-path-link-system";
			} else {
				return "foresight-path-link";
			}
		})
		.attr("marker-end", function(d) {
			if (issue_id && issue_id == d.target.key) {
				return "url(#this)";
			} else {
				return "url(#" + d.type + ")";
			}
		});

	var circle = svg.append("svg:g").selectAll("circle")
		.data(force.nodes())
		.enter()
		.append("svg:a")
		.attr("xlink:href", function(d) {
			return contextPath + "/browse/" + d.name;
		})
		.attr("xlink:target", "_blank")
		.append("svg:circle")
		.attr("class", function(d) {
			if (d.status == 'Resolved' || d.status == 'Closed' || d.status == 'Done') {
				return "foresight-circle foresight-resolved";
			}
			return "foresight-circle";
		})
		.attr("fill", function(data) {
			if (pluginSettings && pluginSettings.nodecolors && pluginSettings.nodecolors[data.type]) {
				return pluginSettings.nodecolors[data.type];
			}
			return "#4a6785";
		})
		.attr("r", function(d) {
			if (issue_id && issue_id == d.key) {
				return radius * 2;
			} else {
				return radius;
			}
		})
		.call(node_drag);

	circle.append("svg:title")
		.text(function(d) { return d.name + ": " + d.summary; });

	var labels = svg.selectAll('text')
		.data(graph.links)
		.enter()
		.append("svg:text")
		.attr("x", function(d) { return (d.source.x + d.target.x) / 2; })
		.attr("y", function(d) { return (d.source.x + d.target.x) / 2; }) 
		.attr("text-anchor", "middle")
		.attr("class", "dependency-link");

	var text = svg.append("svg:g").selectAll("g")
		.data(force.nodes())
		.enter().append("svg:g");

	text.append("svg:text")
		.attr("x", 8)
		.attr("y", ".31em")
		.text(function(d) { 
			if (issue_id && issue_id == d.key) {
				return null;
			} else {
				return d.name; 
			}
		})
		.attr("class", function(d) {
			if (d.status == 'Resolved' || d.status == 'Closed' || d.status == 'Done') {
				return "foresight-text-striked foresight-resolved";
			}
			return "";
		})
		.append("svg:title")
		.text(function(d) { return d.summary; });

	var strikethroughLine = svg.append("svg:g").selectAll("line")
		.data(force.nodes())
		.enter().append("svg:line")
		.attr("x1", 8)
		.attr("y1", 0)
		.attr("x2", function(d) { return d.name.length * 8; })
		.attr("y2", 0)
		.attr("style", function(d) {
			if (d.status == 'Resolved' || d.status == 'Closed' || d.status == 'Done') {
				return "stroke:rgb(0,0,0);stroke-width:1";
			} else {
				return "display:none";
			}
		});

	update_description_types();

	function tick() {
		path.attr("d", function(d) {
			var dx = d.target.x - d.source.x,
				dy = d.target.y - d.source.y,
				dr = Math.sqrt(dx * dx + dy * dy);
			return "M" + d.source.x + "," + d.source.y + "A" + dr + "," + dr + " 0 0,1 " + d.target.x + "," + d.target.y;
		});

		circle.attr("transform", function(d) {
			return "translate(" + d.x + "," + d.y + ")";
		});

		text.attr("transform", function(d) {
			return "translate(" + d.x + "," + d.y + ")";
		});

		labels.attr("x", function(d) { return (d.source.x + d.target.x) / 2; })
			.attr("y", function(d) { return (d.source.y + d.target.y) / 2; });
	}
}

function show_legend() {
	var canvas = document.getElementById("foresight-legend");
	if (!canvas || !pluginSettings || !pluginSettings.nodecolors) return;
	var ctx = canvas.getContext("2d");
	ctx.clearRect(0, 0, canvas.width, canvas.height);
	ctx.lineWidth = 2;
	ctx.strokeStyle = '#333';
	ctx.font = "13px Arial";
	var startX = 10, startY = 10, count = 0;
	for (var node in pluginSettings.nodecolors) {
		count++;
		ctx.fillStyle = pluginSettings.nodecolors[node];
		ctx.fillRect(startX, startY, 70, 35);
		ctx.strokeRect(startX, startY, 70, 35);
		ctx.fillStyle = "#000";
		ctx.fillText(node, startX, startY + 52);
		startX += 115;
		if (count % 7 === 0) {
			startY += 75;
			startX = 10;
		}
	}
}

function foresight_show_onTabReady() {
	if (typeof JIRA !== 'undefined' && JIRA.ViewIssueTabs && JIRA.ViewIssueTabs.onTabReady) {
		JIRA.ViewIssueTabs.onTabReady(function() {
			if (AJS.$('div#foresight, canvas#foresight-legend').length >= 1) {
				foresight_show();
			}
		});
	}
}

function foresight_show() {
	if (!pluginSettings) {
		init_plugin_settings();
	} else {
		show_graph();
	}
}

function init_plugin_settings() {
	AJS.$.get(contextPath + "/plugins/servlet/foresight-settings", function(data) {
		pluginSettings = JSON.parse(data);
		show_graph();
		show_legend();
	});
}

AJS.$(document).ready(function() {
	AJS.$(document).on("change", "#issue-dependency-viewer-form input[name=includeInward]", function() {
		show_graph();
	});
	AJS.$(document).on("change", "#issue-dependency-viewer-form input[name=includeOutward]", function() {
		show_graph();
	});
	AJS.$(document).on("change", "#issue-dependency-viewer-form input[name=includeSystemLinks]", function() {
		show_graph();
	});
	AJS.$(document).on("change", "#dependencyDescriptionTypes", function() {
		update_description_types();
		if (AJS.$("#foresightRendererSelect").val() === "webgl") {
			show_graph();
		}
	});
	AJS.$(document).on("change", "#foresightVersionFilter", function() {
		show_graph();
	});
	AJS.$(document).on("change", "#foresightRelationshipFilter", function() {
		show_graph();
	});
	AJS.$(document).on("change", "#foresightRendererSelect", function() {
		show_graph();
	});
});
