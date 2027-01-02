"""Run against the public DevIntel profile with Playwright and Chromium installed."""
import os
from playwright.sync_api import sync_playwright

with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=os.getenv('CHROMIUM'))
    page = browser.new_page(viewport={'width': 1440, 'height': 990})
    page.set_default_timeout(30000)
    failures = []
    # Collect runtime errors as well as checking visible state.
    page.on('pageerror', lambda error: failures.append(str(error)))
    page.goto(os.getenv('DEVINTEL_URL', 'http://127.0.0.1:8080/'), timeout=120000)
    page.locator('live-telemetry .measurements').wait_for()
    page.get_by_role('button',name='Analyze logs',exact=True).click()
    page.locator('#events').fill('2026-12-12T03:17:12Z | LOG | ledger | deadlock detected')
    page.get_by_text('Investigate evidence →').click()
    page.get_by_text('Database lock contention',exact=True).wait_for()
    page.get_by_role('button',name='Live traffic',exact=True).click()
    page.get_by_text('Log analysis',exact=True).wait_for()
    page.get_by_role('button',name='Incidents',exact=True).click()
    page.get_by_role('button', name='orders', exact=True).click()
    assert page.locator('.event').count() == 3
    page.get_by_text('Clear filter').click()
    page.get_by_text('Show evidence').first.click()
    assert page.locator('.event').count() == 2
    page.get_by_text('View report').click()
    page.locator('.omit').filter(has_text='orders').click()
    assert 'NORMAL' in page.locator('.trial').inner_text()
    with page.expect_download() as result:
        page.get_by_text('Export evidence').click()
    assert 'HikariPool' in result.value.path().read_text()
    page.get_by_text('Close ×').click()
    page.locator('select').select_option('INC-1038')
    assert 'Kafka' in page.locator('h1').inner_text()
    page.get_by_role('button',name='Code explorer',exact=True).click()
    page.get_by_placeholder('Find class, method or API').fill('Correlation')
    page.locator('.types button').first.click()
    assert 'CaseController' in page.locator('.explorer section').last.inner_text()
    page.get_by_label('Toggle theme').click()
    page.set_viewport_size({'width': 390, 'height': 844})
    page.locator('nav button').first.click()
    page.locator('live-telemetry .measurements').wait_for()
    assert page.evaluate('document.documentElement.scrollWidth') <= 390
    page.set_viewport_size({"width":1440,"height":990})
    page.get_by_role('button',name='Ask DevIntel',exact=True).click()
    assert 'ingestion_outbox' in page.locator('.reply').inner_text()
    assert 'KnowledgeServiceImpl.submit' in page.locator('.reply').inner_text()
    page.get_by_label('Ask about code').fill('Which table does GET /api/knowledge/documents use?')
    page.get_by_label('Ask about code').press('Enter')
    assert 'ingestion_outbox' not in page.locator('.reply').inner_text()
    assert 'SELECT' in page.locator('.dbrow').first.inner_text()
    page.get_by_text('Trace POST /api/knowledge/search',exact=True).click()
    assert page.locator('.dbrow').count()==2
    prompt = page.get_by_label("Ask about code")
    page.get_by_text("Traffic by route",exact=True).click()
    page.get_by_role("columnheader",name="failure_pct").wait_for()
    page.get_by_text("Update every 15 seconds",exact=True).click()
    with page.expect_response("**/api/ai/tables/ask",timeout=22000) as update:
        page.get_by_text("Pause live updates",exact=True).wait_for()
    assert update.value.status==200
    page.get_by_text("Pause live updates",exact=True).click()
    page.get_by_text("Connected tables",exact=True).click()
    page.get_by_text("gateway_samples ↗",exact=True).click()
    page.get_by_role("columnheader",name="elapsed_us").wait_for()
    prompt.fill("What are the data in gateway_samples table?")
    prompt.press("Enter")
    results = page.get_by_role("table",name="Database results")
    results.locator("tbody tr").first.wait_for()
    assert "elapsed_us" in results.inner_text()
    prompt.fill("Show 2 rows from gateway_samples")
    prompt.press("Enter")
    page.get_by_text("Showing 2 rows",exact=False).wait_for()
    assert results.locator("tbody tr").count()==2
    page.set_viewport_size({"width":390,"height":844})
    assert page.evaluate("document.documentElement.scrollWidth") <= 390
    page.set_viewport_size({"width":1440,"height":990})
    for question, error in [("What are the data in xyz table?", "No matching table"),
                            ("Show rows from documents", "requires the local stack")]:
        prompt.fill(question)
        prompt.press("Enter")
        page.get_by_role("alert").filter(has_text=error).wait_for()
        assert results.count()==0
    page.get_by_role('button',name='Health replay',exact=True).click()
    assert page.locator('.healthCards .Failing').count()==1
    page.get_by_text('10 PM · Baseline').click()
    assert page.locator('.healthCards .Healthy').count()==4
    page.get_by_text('9:09 AM · Peak').click()
    assert '12×' in page.locator('health-replay').inner_text()
    page.get_by_text('Investigate INC-1042').click()
    assert 'Database connection pool' in page.locator('h1').inner_text()
    assert not failures, failures
    print("Dashboard interactions passed")
