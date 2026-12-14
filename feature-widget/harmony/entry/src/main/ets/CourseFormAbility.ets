import { Want } from '@kit.AbilityKit'
import { FormExtensionAbility, formBindingData, formInfo } from '@kit.FormKit'
import { CardState, cardState } from './Schedule'
import { readSchedule, scheduleRefresh, trackCard, updateCard } from './WidgetStore'

export default class CourseFormAbility extends FormExtensionAbility {
  private content(): CardState {
    try {
      return cardState(readSchedule(this.context.filesDir), Date.now())
    } catch {
      return cardState([], Date.now())
    }
  }

  onAddForm(want: Want): formBindingData.FormBindingData {
    const id = String(want.parameters?.[formInfo.FormParam.IDENTITY_KEY] ?? '')
    const state = this.content()
    if (want.parameters?.[formInfo.FormParam.TEMPORARY_KEY] !== true) {
      trackCard(this.context.filesDir, id, true)
      scheduleRefresh(id, state.minutes)
    }
    return formBindingData.createFormBindingData(state)
  }

  onCastToNormalForm(id: string): void {
    trackCard(this.context.filesDir, id, true)
    this.onUpdateForm(id)
  }

  onUpdateForm(id: string): void {
    updateCard(id, this.content()).catch(() => {
      console.warn('Card update unavailable')
    })
  }

  onFormEvent(id: string, message: string): void {
    this.onUpdateForm(id)
  }

  onRemoveForm(id: string): void {
    trackCard(this.context.filesDir, id, false)
  }

  onAcquireFormState(want: Want): formInfo.FormState {
    return formInfo.FormState.READY
  }
}
