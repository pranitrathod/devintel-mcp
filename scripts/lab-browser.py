"""Playwright test for the private, opt-in Traffic lab."""
import os
from playwright.sync_api import sync_playwright
with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=os.getenv('CHROMIUM'))
    page = browser.new_page(viewport={'width':1440,'height':950})
    errors = []
    page.on('pageerror',lambda error:errors.append(str(error)))
    page.goto(os.getenv("LAB_DASHBOARD","http://127.0.0.1:8083/")+"#lab")
    run=page.get_by_role("button",name="Run traffic ↗",exact=True)
    run.wait_for()
    assert run.is_disabled()
    page.get_by_label('Analyst token').fill(os.environ['DEVINTEL_TOKEN'])
    run.click()
    page.locator("traffic-lab").get_by_text('Inventory concurrency limit reached',exact=True).last.wait_for()
    page.locator('.hop').filter(has_text="capacity_rejected").wait_for()
    assert page.locator('.hop').count()==3
    page.locator('traffic-lab button').filter(has_text="RECOVERY").click()
    assert page.locator('traffic-lab strong').filter(has_text="Healthy").count()==3
    page.set_viewport_size({"width":390,"height":844})
    assert page.evaluate("document.documentElement.scrollWidth")<=390
    page.set_viewport_size({"width":1440,"height":950})
    page.get_by_text('Investigate incident →',exact=True).click()
    page.locator('.meta').filter(has_text='LAB-').wait_for()
    page.get_by_text('View report').click()
    page.get_by_text('Generate AI RCA',exact=True).wait_for()
    assert not errors,errors
    print('Lab browser passed on desktop and mobile')
