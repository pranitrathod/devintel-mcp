"""Run against a DevIntel demo with Playwright and Chromium installed."""
import os
from playwright.sync_api import sync_playwright

with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=os.getenv('CHROMIUM'))
    page = browser.new_page(viewport={'width': 1440, 'height': 990})
    page.set_default_timeout(30000)
    failures = []
    page.on('pageerror', lambda error: failures.append(str(error)))
    page.goto(os.getenv('DEVINTEL_URL', 'http://127.0.0.1:8080/'), timeout=120000)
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
    page.locator('nav button').nth(1).click()
    page.get_by_placeholder('Find class, method or API').fill('Correlation')
    page.locator('.types button').first.click()
    assert 'CaseController' in page.locator('.explorer section').last.inner_text()
    page.get_by_label('Toggle theme').click()
    page.set_viewport_size({'width': 390, 'height': 844})
    page.locator('nav button').first.click()
    assert page.evaluate('document.documentElement.scrollWidth') <= 390
    assert not failures, failures
    print("Dashboard interactions passed")
