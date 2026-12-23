"""Run after the HTTP checks against the same local demo app."""
from pathlib import Path
import secrets
from playwright.sync_api import sync_playwright, expect


def signup(page, handle):
    page.goto("http://127.0.0.1:8080/")
    page.click("#toggle")
    page.fill("#user", handle)
    page.fill("#password", secrets.token_urlsafe(18))
    page.click("#submitAuth")
    expect(page.locator("#owner")).to_have_text("@" + handle, timeout=15000)


with sync_playwright() as playwright:
    browser = playwright.chromium.launch()
    Path("out").mkdir(exist_ok=True)
    for width, height in [(1280, 880), (390, 844)]:
        sender = "asha_" + secrets.token_hex(3)
        recipient = "veer_" + secrets.token_hex(3)
        page = browser.new_page(viewport={"width": width, "height": height})
        errors = []
        page.on("pageerror", lambda error: errors.append(str(error)))
        signup(page, recipient)
        page.click("#logout")
        expect(page.locator("#guest")).to_be_visible()
        signup(page, sender)
        page.fill("#recipient", recipient)
        page.fill("#amount", "1200")
        page.click("#review")
        page.click("#send")
        expect(page.locator("#notice")).to_contain_text("Insufficient")
        page.fill("#amount", "125.50")
        page.click("#review")
        page.click("#send")
        expect(page.locator("#balance")).to_contain_text("874.50")
        expect(page.locator(".entry")).to_contain_text(recipient)
        assert page.evaluate("document.body.scrollWidth <= innerWidth")
        page.screenshot(path=f"out/wallet-{width}.png", full_page=True)
        assert not errors, errors
        page.close()
    browser.close()
