// 配置编辑视图只在主线程操作 UIKit，输入法组词期间不替换属性文本。
import Shared
import UIKit

final class ProfileEditorFactory: NSObject, TemplateEditorFactory {
    func create(text: String, readOnly: Bool) -> TemplateIOSDocument {
        MainActor.assumeIsolated { ProfileEditorHost(text: text, readOnly: readOnly) }
    }
}

@MainActor
private final class ProfileEditorHost: UIView, UITextViewDelegate, @preconcurrency TemplateIOSDocument {
    private let view = ConfigurationEditorTextViewFactory.make()
    var host: UIView { self }
    private var pending: Task<Void, Never>?
    private var rendering = false
    private var colored = NSRange(location: 0, length: 0)

    init(text: String, readOnly: Bool) {
        super.init(frame: .zero)
        addSubview(view)
        view.textView.isEditable = !readOnly
        view.textView.isFindInteractionEnabled = true
        view.textView.text = text
        view.textView.delegate = self
        if readOnly {
            view.lineNumberView.refresh(text: text, selectedLocation: 0)
        } else {
            textViewDidChange(view.textView)
        }
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError() }

    // 查找和替换使用 iOS 原生查找栏，预览禁止改写。
    func content() -> String { view.textView.text ?? "" }
    func composing() -> Bool { view.textView.markedTextRange != nil }
    func find(replace: Bool) {
        let input = view.textView
        input.becomeFirstResponder()
        input.findInteraction?.presentFindNavigator(showingReplace: replace && input.isEditable)
    }
    func undo() { view.textView.undoManager?.undo() }
    func redo() { view.textView.undoManager?.redo() }

    // 使用 UITextInput 替换，保留撤销记录，不能直接赋给 attributedText。
    func replaceAll(value: String) {
        let input = view.textView
        guard input.isEditable, !composing(),
              let range = input.textRange(from: input.beginningOfDocument, to: input.endOfDocument) else { return }
        let caret = input.selectedRange.location
        input.replace(range, withText: value)
        input.selectedRange = NSRange(location: min(caret, input.textStorage.length), length: 0)
        textViewDidChange(input)
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        view.frame = bounds
        if !view.textView.isEditable {
            view.layoutIfNeeded()
            highlightVisible()
        }
    }

    // 只有最新的输入快照可刷新高亮，旧任务不得覆盖光标或新文本。
    func textViewDidChange(_ textView: UITextView) {
        guard !rendering else { return }
        pending?.cancel()
        let text = textView.text ?? ""
        guard textView.markedTextRange == nil else { return }
        pending = Task { [weak self] in
            try? await Task.sleep(for: .milliseconds(130))
            guard !Task.isCancelled else { return }
            let spans = await Task.detached(priority: .userInitiated) {
                ConfigurationSyntaxHighlighter.spans(in: text)
            }.value
            guard let self, !Task.isCancelled, self.view.textView.markedTextRange == nil,
                  self.view.textView.text == text else { return }
            rendering = true
            ConfigurationEditorTextViewFactory.render(text, spans: spans, in: view)
            rendering = false
        }
    }

    func textViewDidChangeSelection(_ textView: UITextView) {
        if !rendering { view.lineNumberView.updateSelection(textView.selectedRange.location) }
    }

    func scrollViewDidScroll(_ scrollView: UIScrollView) {
        view.lineNumberView.setNeedsDisplay()
        if !view.textView.isEditable { highlightVisible() }
    }

    // 只读文档的字符下标固定。相邻视口复用已着色范围，查找仍作用于整个文本。
    private func highlightVisible() {
        let input = view.textView
        let layout = input.layoutManager
        guard !rendering, input.bounds.height > 0, input.textStorage.length > 0 else { return }
        let rect = input.bounds.insetBy(dx: -64, dy: -input.bounds.height)
        let glyphs = layout.glyphRange(forBoundingRect: rect, in: input.textContainer)
        guard glyphs.location != NSNotFound, glyphs.length > 0 else { return }
        let characters = layout.characterRange(forGlyphRange: glyphs, actualGlyphRange: nil)
        let source = input.textStorage.string as NSString
        let range = source.lineRange(for: characters)
        if range == colored { return }
        colored = range
        pending?.cancel()
        let fragment = source.substring(with: range)
        pending = Task { [weak self] in
            await Task.yield()
            guard !Task.isCancelled else { return }
            let spans = await Task.detached(priority: .userInitiated) {
                ConfigurationSyntaxHighlighter.spans(in: fragment)
            }.value
            guard let self, !Task.isCancelled, self.colored == range else { return }
            self.applyPreview(fragment, spans: spans, range: range)
        }
    }

    // 只写可见区域的前景色，不改变正文、自适应字体及选区。
    private func applyPreview(_ fragment: String, spans: [ConfigurationSyntaxHighlighter.Span], range: NSRange) {
        let input = view.textView
        guard let font = input.font else { return }
        let coloredText = ConfigurationSyntaxHighlighter.attributedString(for: fragment, spans: spans, baseFont: font)
        rendering = true
        input.textStorage.beginEditing()
        defer { input.textStorage.endEditing(); rendering = false }
        coloredText.enumerateAttributes(in: NSRange(location: 0, length: coloredText.length)) { attributes, part, _ in
            let position = NSRange(location: range.location + part.location, length: part.length)
            if let color = attributes[.foregroundColor] {
                input.textStorage.addAttribute(.foregroundColor, value: color, range: position)
            }
        }
    }
}
