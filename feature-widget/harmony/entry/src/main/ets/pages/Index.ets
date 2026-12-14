import { common, Want } from '@kit.AbilityKit'
import { picker } from '@kit.CoreFileKit'
import { formInfo, formProvider } from '@kit.FormKit'
import { CardRow, Lesson, cardRow } from '../Schedule'
import { importFile, readSchedule, refreshCards, saveSchedule } from '../WidgetStore'

@Entry
@Component
struct Index {
  @State private current: Lesson[] = []
  @State private preview: Lesson[] = []
  @State private busy: boolean = false
  @State private status: ResourceStr = ''
  @State private retryRefresh: boolean = false
  @State private canOpenManager: boolean = typeof formProvider.openFormManager === 'function'
  @State private now: number = Date.now()
  private directory: string = ''

  aboutToAppear(): void {
    this.directory = getContext(this).filesDir
    try {
      this.current = readSchedule(this.directory)
    } catch {
      this.status = $r('app.string.invalid')
    }
  }

  onPageShow(): void {
    this.now = Date.now()
  }

  private addCard(name: string, dimension: formInfo.FormDimension): void {
    try {
      const context = this.getUIContext().getHostContext() as common.UIAbilityContext
      const want: Want = {
        bundleName: context.abilityInfo.bundleName,
        abilityName: 'CourseFormAbility',
        parameters: {
          'ohos.extra.param.key.form_dimension': dimension,
          'ohos.extra.param.key.form_name': name,
          'ohos.extra.param.key.module_name': 'entry'
        }
      }
      formProvider.openFormManager(want)
    } catch {
      this.canOpenManager = false
    }
  }

  private async pick(): Promise<void> {
    if (this.busy) return
    this.busy = true
    this.status = ''
    try {
      const options = new picker.DocumentSelectOptions()
      options.maxSelectNumber = 1
      options.fileSuffixFilters = ['JSON|.json']
      const context = this.getUIContext().getHostContext() as common.UIAbilityContext
      const selection = await new picker.DocumentViewPicker(context).select(options)
      if (selection.length > 0) this.preview = await importFile(selection[0])
    } catch {
      this.status = $r('app.string.invalid')
    } finally {
      this.busy = false
    }
  }

  private async update(lessons: Lesson[], save: boolean): Promise<void> {
    if (this.busy) return
    this.busy = true
    this.status = ''
    this.now = Date.now()
    let refreshedFromStorage = !save
    try {
      if (save) {
        saveSchedule(this.directory, lessons)
        refreshedFromStorage = true
        this.current = lessons
        this.preview = []
      }
      const count = await refreshCards(this.directory, lessons)
      this.retryRefresh = false
      this.status = lessons.length === 0 ? $r('app.string.cleared') :
        (count > 0 ? $r('app.string.updated', count) : $r('app.string.ready'))
    } catch {
      this.retryRefresh = refreshedFromStorage
      this.status = refreshedFromStorage ? $r('app.string.failed') : $r('app.string.save_failed')
    } finally {
      this.busy = false
    }
  }

  private confirmClear(): void {
    AlertDialog.show({
      title: $r('app.string.clear'),
      message: $r('app.string.clear_detail'),
      primaryButton: { value: $r('app.string.cancel'), action: () => {} },
      secondaryButton: { value: $r('app.string.clear'), action: () => { this.update([], true) } }
    })
  }

  @Builder
  lessonList(lessons: Lesson[]) {
    Column({ space: 12 }) {
      Text(lessons.length > 0 ? $r('app.string.total', lessons.length) : $r('app.string.finished'))
        .fontSize(14).fontColor($r('app.color.accent'))
      ForEach(lessons.slice(0, 3).map((lesson: Lesson): CardRow => cardRow(lesson, this.now)), (row: CardRow) => {
        Column({ space: 4 }) {
          Text(row.title).fontSize(17).fontWeight(FontWeight.Medium).fontColor($r('app.color.text'))
            .maxLines(2).textOverflow({ overflow: TextOverflow.Ellipsis })
          Text(`${row.day}  ${row.time}  ${row.room}`).fontSize(14).fontColor($r('app.color.secondary'))
            .maxLines(2).textOverflow({ overflow: TextOverflow.Ellipsis })
        }.alignItems(HorizontalAlign.Start).width('100%')
      })
    }.width('100%').padding(16).backgroundColor($r('app.color.highlight')).borderRadius(20)
    .alignItems(HorizontalAlign.Start)
  }

  build() {
    Scroll() {
      Column({ space: 16 }) {
        Text($r('app.string.manage')).fontSize(24).fontWeight(FontWeight.Bold).fontColor($r('app.color.text'))
        Text($r('app.string.instructions')).fontSize(15).fontColor($r('app.color.secondary'))
        if (this.preview.length > 0) {
          this.lessonList(this.preview)
          Text($r('app.string.replace')).fontColor($r('app.color.secondary')).fontSize(14)
          Button($r('app.string.apply')).width('100%').height(48).enabled(!this.busy)
            .backgroundColor($r('app.color.accent')).fontColor($r('app.color.surface'))
            .onClick(() => { this.update(this.preview, true) })
          Button($r('app.string.cancel')).width('100%').height(48).enabled(!this.busy)
            .backgroundColor($r('app.color.highlight')).fontColor($r('app.color.text'))
            .onClick(() => { this.preview = [] })
        } else {
          if (this.current.length > 0) {
            this.lessonList(this.current.filter((lesson: Lesson) => lesson.end > this.now))
            if (this.canOpenManager) {
              Button($r('app.string.add_next')).width('100%').height(48).enabled(!this.busy)
                .backgroundColor($r('app.color.accent')).fontColor($r('app.color.surface'))
                .onClick(() => { this.addCard('CurSimpleNext', formInfo.FormDimension.Dimension_2_2) })
              Button($r('app.string.add_today')).width('100%').height(48).enabled(!this.busy)
                .backgroundColor($r('app.color.accent')).fontColor($r('app.color.surface'))
                .onClick(() => { this.addCard('CurSimpleToday', formInfo.FormDimension.Dimension_2_4) })
            } else {
              Text($r('app.string.add_manually')).fontSize(15).fontColor($r('app.color.secondary'))
            }
          }
          Button($r('app.string.choose')).width('100%').height(48).enabled(!this.busy)
            .backgroundColor(this.current.length > 0 ? $r('app.color.highlight') : $r('app.color.accent'))
            .fontColor(this.current.length > 0 ? $r('app.color.accent') : $r('app.color.surface'))
            .onClick(() => { this.pick() })
          if (this.current.length > 0 || this.retryRefresh) {
            Button($r('app.string.refresh')).width('100%').height(48).enabled(!this.busy)
              .backgroundColor($r('app.color.highlight')).fontColor($r('app.color.accent'))
              .onClick(() => { this.update(this.current, false) })
          }
          if (this.current.length > 0) {
            Button($r('app.string.clear')).width('100%').height(48).enabled(!this.busy)
              .backgroundColor($r('app.color.surface')).fontColor($r('app.color.error'))
              .border({ width: 1, color: $r('app.color.error') }).onClick(() => { this.confirmClear() })
          }
        }
        if (this.busy) {
          LoadingProgress().width(32).height(32).color($r('app.color.accent'))
        } else if (this.status !== '') {
          Text(this.status).fontSize(14).fontColor($r('app.color.secondary'))
        }
      }.padding({ left: 20, right: 20, top: 40, bottom: 32 }).width('100%').alignItems(HorizontalAlign.Start)
    }.width('100%').height('100%').backgroundColor($r('app.color.surface')).align(Alignment.Top)
  }
}
